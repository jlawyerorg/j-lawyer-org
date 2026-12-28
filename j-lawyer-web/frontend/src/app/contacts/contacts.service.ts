import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { catchError, defer, finalize, forkJoin, map, Observable, of, shareReplay, switchMap } from 'rxjs';
import { API_ROOT } from '../core/api';
import {
  ContactCase, ContactData, ContactInvolvement, ContactDetail, ContactDocument, ContactField, ContactKV, ContactSection,
  ContactFilter, ContactOverview, ContactRelation, ContactRelationType, ContactTag, ContactType, RecipientSuggestion,
  SimilarContact, toContactRelationType,
} from './contact.models';
import { MultiValueTagDef } from '../akten/case.models';

const CONTACTS_V1 = `${API_ROOT}/v1/contacts`;
const CONTACTS_V2 = `${API_ROOT}/v2/contacts`;
const CONTACTS_V5 = `${API_ROOT}/v5/contacts`;
const CONTACTS_V7 = `${API_ROOT}/v7/contacts`;
const CONTACTS_V8 = `${API_ROOT}/v8/contacts`;
const RELATION_TYPES_V8 = `${API_ROOT}/v8/configuration/contact-relation-types`;
const CASES_PARTIES = (caseId: string) => `${API_ROOT}/v1/cases/${caseId}/parties`;
const TAG_TEMPLATES_V7 = `${API_ROOT}/v7/configuration/optiongroups/address.tags`;
const MV_TAGS_V7 = `${API_ROOT}/v7/configuration/tags/multivalue/address`;
const PAGE_SIZE = 50;
/**
 * Minimum similarity for the duplicate warning — the desktop AddressPanel asks
 * AddressService.similaritySearch(dto, 0.85f). The REST endpoint POST /v1/contacts/similar uses a
 * lower fixed threshold (0.6), so the client recomputes the same score and filters to 0.85.
 */
const SIMILARITY_THRESHOLD = 0.85;

/** Wire shapes returned by j-lawyer-io (only the fields we consume). */
interface ContactListDto {
  id: string; title: string; salutation: string; firstName: string; name: string;
  company: string; department: string; street: string; streetNumber: string;
  zipCode: string; city: string; country: string; phone: string; mobile: string;
  email: string; website: string;
}
interface ContactPageDto { total: number; offset: number; limit: number; items: ContactListDto[]; }
// RestfulContactV2 (GET /v2/contacts/{id}). Jackson omits empty fields, so all are optional.
interface ContactDto {
  id: string;
  title?: string; salutation?: string; firstName?: string; firstName2?: string; name?: string;
  company?: string; department?: string;
  street?: string; streetNumber?: string; zipCode?: string; city?: string; country?: string;
  state?: string; district?: string; adjunct?: string;
  phone?: string; mobile?: string; fax?: string;
  email?: string; emailHome?: string; emailMisc?: string; website?: string; beaSafeId?: string;
  birthDate?: string; birthName?: string; placeOfBirth?: string; dateOfDeath?: string;
  nationality?: string; profession?: string; role?: string; initials?: string;
  degreePrefix?: string; degreeSuffix?: string; titleInAddress?: string;
  legalForm?: string; companyRegistrationNumber?: string; companyRegistrationCourt?: string;
  vatId?: string; tin?: string;
  bankName?: string; bankCode?: string; bankAccount?: string; bankAccountOwner?: string;
  sepaReference?: string; sepaSince?: string; leitwegId?: string;
  legalProtection?: number; insuranceName?: string; insuranceNumber?: string; insurant?: string;
  trafficLegalProtection?: number; trafficInsuranceName?: string; trafficInsuranceNumber?: string; trafficInsurant?: string;
  motorLegalProtection?: number; motorInsuranceName?: string; motorInsuranceNumber?: string; motorInsurant?: string;
  deductible?: number; deductibleAmount?: number; trafficDeductible?: number; trafficDeductibleAmount?: number;
  motorDeductible?: number; motorDeductibleAmount?: number;
  taxDeduction?: number;
  complimentaryClose?: string; notice?: string;
  custom1?: string; custom2?: string; custom3?: string;
  externalId?: string; externalId2?: string; externalId3?: string; externalId4?: string; externalId5?: string;
}
interface TagDto { id: string; name?: string; tagValue?: string; }
interface MultiValueTagDto { tagName?: string; values?: string[]; }
// RestfulContactOverviewV1 (POST /v1/contacts/similar).
interface SimilarContactDto {
  id: string; name?: string; firstName?: string; company?: string;
  street?: string; streetNumber?: string; zipCode?: string; city?: string;
}
interface AddressDocDto { id: string; name: string; size: number; creationDate: string; changeDate: string; }
interface ContactCaseDto { id: string; fileNumber: string; name: string; reason: string; dateChanged: string; }
interface CasePartyDto { addressId?: string; involvementType?: string; }
interface PartyTypeDto { name?: string; color?: number; }
// RestfulContactRelationV8 (GET /v8/contacts/{id}/relations); the label is resolved for that side.
interface ContactRelationDto {
  id: string; label?: string; typeId?: string; typeName?: string; symmetric?: boolean;
  color?: number; note?: string; creationDate?: string; createdBy?: string;
  otherContactId?: string; otherContactName?: string; otherContactCompany?: string; otherContactCity?: string;
}

/**
 * Contact data access against the real REST API. The list is filtered/searched and paginated
 * server-side (GET /v8/contacts/page, infinite scroll via {@link loadMore}); the full contact
 * detail is fetched lazily per selection (GET /v1/contacts/{id}). The Bearer token is attached
 * by authInterceptor.
 */
@Injectable({ providedIn: 'root' })
export class ContactsService {
  private readonly http = inject(HttpClient);

  /** Accumulated rows across the pages loaded so far (server-side paginated). */
  readonly overviews = signal<ContactOverview[]>([]);
  readonly total = signal(0);
  readonly listLoading = signal(false);
  readonly listError = signal(false);
  /** The raw (writable) DTO of the contact loaded last, so the editor can clone it for edits. */
  readonly rawSelected = signal<ContactData | null>(null);
  /** True while a create/update/delete write is in flight. */
  readonly saving = signal(false);

  private currentFilter: ContactFilter = 'all';
  private currentSearch = '';
  private requestSeq = 0;

  get filter(): ContactFilter {
    return this.currentFilter;
  }

  /** True while more pages are available for the current filter/search. */
  get hasMore(): boolean {
    return this.overviews().length < this.total();
  }

  /** (Re)loads the first page with the given filter (server-side). */
  setFilter(filter: ContactFilter): void {
    this.currentFilter = filter;
    this.reload();
  }

  /** (Re)loads the first page with the given search term (server-side). */
  setSearch(search: string): void {
    this.currentSearch = search;
    this.reload();
  }

  /** Loads the first page for the current filter/search (also used for retry). */
  reload(): void {
    this.fetchPage(0, true);
  }

  /** Appends the next page (infinite scroll). No-op while loading or when exhausted. */
  loadMore(): void {
    if (this.listLoading() || !this.hasMore) {
      return;
    }
    this.fetchPage(this.overviews().length, false);
  }

  private fetchPage(offset: number, reset: boolean): void {
    this.listLoading.set(true);
    this.listError.set(false);
    const seq = ++this.requestSeq;

    let params = new HttpParams()
      .set('offset', String(offset))
      .set('limit', String(PAGE_SIZE))
      .set('filter', this.currentFilter);
    if (this.currentSearch.trim()) {
      params = params.set('q', this.currentSearch.trim());
    }

    this.http.get<ContactPageDto>(`${CONTACTS_V8}/page`, { params }).subscribe({
      next: (page) => {
        if (seq !== this.requestSeq) {
          return; // a newer request superseded this one
        }
        const rows = (page.items ?? []).map(toOverview);
        this.overviews.update((cur) => (reset ? rows : [...cur, ...rows]));
        this.total.set(page.total ?? rows.length);
        this.listLoading.set(false);
      },
      error: () => {
        if (seq !== this.requestSeq) {
          return;
        }
        this.listError.set(true);
        this.listLoading.set(false);
      },
    });
  }

  /**
   * Stateless recipient typeahead for the mail composer: searches the (global) address book and
   * returns name + primary email for contacts that have one. Does not touch the list state.
   */
  searchRecipients(query: string, limit = 8): Observable<RecipientSuggestion[]> {
    const term = query.trim();
    if (term.length < 2) { return of([]); }
    const params = new HttpParams()
      .set('offset', '0').set('limit', String(limit)).set('filter', 'all').set('q', term);
    return this.http.get<ContactPageDto>(`${CONTACTS_V8}/page`, { params }).pipe(
      map((page) => (page.items ?? [])
        .filter((c) => (c.email ?? '').trim())
        .map((c) => ({ label: displayNameOf(c.company, c.firstName, c.name), email: c.email.trim() }))),
      catchError(() => of([])),
    );
  }

  /**
   * The send channels of a contact (e-mail addresses + beA Safe-ID) — side-effect free, unlike
   * {@link loadDetail}, for composers prefilling recipients from case parties; null on error.
   */
  sendChannels(id: string): Observable<{ name: string; emails: string[]; beaSafeId: string } | null> {
    return this.http.get<ContactDto>(`${CONTACTS_V2}/${id}`).pipe(
      map((dto) => ({
        name: displayNameOf(dto.company ?? '', dto.firstName ?? '', dto.name ?? ''),
        emails: [dto.email, dto.emailHome, dto.emailMisc].map((e) => (e ?? '').trim()).filter(Boolean),
        beaSafeId: (dto.beaSafeId ?? '').trim(),
      })),
      catchError(() => of(null)),
    );
  }

  /** Loads a full contact (the richer v2 detail); null on error. Also stashes the raw DTO for editing. */
  loadDetail(id: string): Observable<ContactDetail | null> {
    return this.http.get<ContactDto>(`${CONTACTS_V2}/${id}`).pipe(
      map((dto) => { this.rawSelected.set(dto); return toDetail(dto); }),
      catchError(() => { this.rawSelected.set(null); return of(null); }),
    );
  }

  /**
   * Creates (no id) or updates (with id) a contact via the v2 endpoints, returning the saved DTO
   * (with its id). The caller sends the full working copy so unedited fields round-trip unchanged.
   */
  save(data: ContactData): Observable<ContactData> {
    const url = data.id ? `${CONTACTS_V2}/update` : `${CONTACTS_V2}/create`;
    return defer(() => {
      this.saving.set(true);
      return this.http.put<ContactData>(url, data);
    }).pipe(finalize(() => this.saving.set(false)));
  }

  /** Deletes a contact (DELETE /v2/contacts/{id}/delete). */
  remove(id: string): Observable<unknown> {
    return defer(() => {
      this.saving.set(true);
      return this.http.delete(`${CONTACTS_V2}/${encodeURIComponent(id)}/delete`);
    }).pipe(finalize(() => this.saving.set(false)));
  }

  /**
   * Cases the contact is involved in (GET /v5/contacts/{id}/cases), newest change first; [] on
   * error. The case-overview DTO carries no role, so for each case we read its parties
   * (/v1/cases/{id}/parties), match the party whose addressId is this contact and take its
   * involvement type as the role, coloured via the configured party types (like the case view).
   */
  cases(id: string): Observable<ContactCase[]> {
    return forkJoin({
      list: this.http.get<ContactCaseDto[]>(`${CONTACTS_V5}/${id}/cases`).pipe(catchError(() => of([]))),
      colors: this.partyTypeColors(),
    }).pipe(
      switchMap(({ list, colors }) => {
        const rows = list ?? [];
        if (!rows.length) { return of([] as ContactCase[]); }
        return forkJoin(rows.map((c) =>
          this.http.get<CasePartyDto[]>(`${CASES_PARTIES(c.id)}`).pipe(
            catchError(() => of([] as CasePartyDto[])),
            map((parties) => {
              const role = (parties ?? []).find((p) => p.addressId === id)?.involvementType ?? '';
              return {
                id: c.id,
                fileNumber: c.fileNumber ?? '',
                name: c.name ?? '',
                reason: c.reason ?? '',
                dateChanged: isoDate(c.dateChanged),
                role,
                roleColor: colors.get(role) ?? '',
              } satisfies ContactCase;
            }),
          )));
      }),
      map((rows) => rows.sort((a, b) => (a.dateChanged < b.dateChanged ? 1 : a.dateChanged > b.dateChanged ? -1 : 0))),
      catchError(() => of([])),
    );
  }

  /**
   * Every involvement of the contact in a case — one row per (case, role), unlike {@link cases}
   * which keeps only the first role per case. Read from GET /v5/contacts/{id}/cases plus each
   * case's parties (/v1/cases/{id}/parties). Used for the conflict-of-interest check when a contact
   * is added to a case (desktop: ConflictOfInterestUtils). Errors propagate, so the caller can tell
   * "no other cases" from "could not check".
   */
  involvements(id: string): Observable<ContactInvolvement[]> {
    return this.http.get<ContactCaseDto[]>(`${CONTACTS_V5}/${id}/cases`).pipe(
      switchMap((list) => {
        const rows = list ?? [];
        if (!rows.length) { return of([] as ContactInvolvement[][]); }
        return forkJoin(rows.map((c) =>
          this.http.get<CasePartyDto[]>(`${CASES_PARTIES(c.id)}`).pipe(
            catchError(() => of([] as CasePartyDto[])),
            map((parties) => (parties ?? [])
              .filter((p) => p.addressId === id && !!p.involvementType)
              .map((p) => ({
                caseId: c.id, fileNumber: c.fileNumber ?? '', name: c.name ?? '', role: p.involvementType ?? '',
              } satisfies ContactInvolvement))),
          )));
      }),
      map((perCase) => perCase.flat()),
    );
  }

  private partyTypeColors$?: Observable<Map<string, string>>;

  /** Party-type name -> CSS hex colour, from the configured party types. Cached app-wide. */
  private partyTypeColors(): Observable<Map<string, string>> {
    this.partyTypeColors$ ??= this.http.get<PartyTypeDto[]>(`${API_ROOT}/v1/cases/party/types`).pipe(
      map((list) => new Map((list ?? []).filter((t) => t.name).map((t) => [t.name!, rgbHex(t.color)] as const))),
      catchError(() => of(new Map<string, string>())),
      shareReplay(1),
    );
    return this.partyTypeColors$;
  }

  /**
   * Uploads a new document to a contact (POST /v7/contacts/document/create). The file content is
   * sent base64-encoded; the server derives the type from the file name. Returns the created
   * document metadata.
   */
  uploadDocument(contactId: string, fileName: string, base64content: string): Observable<unknown> {
    return this.http.post(`${CONTACTS_V7}/document/create`, { contactId, fileName, base64content });
  }

  /** Soft-deletes a contact document, moving it to the recycle bin (DELETE /v7/contacts/document/{id}/delete). */
  deleteDocument(documentId: string): Observable<unknown> {
    return this.http.delete(`${CONTACTS_V7}/document/${encodeURIComponent(documentId)}/delete`);
  }

  /** Documents attached directly to the contact (GET /v7/contacts/{id}/documents); [] on error. */
  documents(id: string): Observable<ContactDocument[]> {
    return this.http.get<AddressDocDto[]>(`${CONTACTS_V7}/${id}/documents`).pipe(
      map((rows) => (rows ?? []).map(toContactDocument)),
      catchError(() => of([])),
    );
  }

  /**
   * Stateless contact search for the relationship picker (GET /v8/contacts/page); [] on error and
   * for terms shorter than two characters. Does not touch the list state.
   */
  searchContacts(query: string, limit = 20): Observable<ContactOverview[]> {
    const term = query.trim();
    if (term.length < 2) { return of([]); }
    const params = new HttpParams()
      .set('offset', '0').set('limit', String(limit)).set('filter', 'all').set('q', term);
    return this.http.get<ContactPageDto>(`${CONTACTS_V8}/page`, { params }).pipe(
      map((page) => (page.items ?? []).map(toOverview)),
      catchError(() => of([])),
    );
  }

  /**
   * The contact's relationships (GET /v8/contacts/{id}/relations), each already worded from this
   * contact's side; [] on error. Read only by this call — never together with the contact itself,
   * since relationships form a graph.
   */
  relations(id: string): Observable<ContactRelation[]> {
    return this.http.get<ContactRelationDto[]>(`${CONTACTS_V8}/${encodeURIComponent(id)}/relations`).pipe(
      map((rows) => (rows ?? []).map(toContactRelation)),
      catchError(() => of([])),
    );
  }

  /** How many relationships a contact carries (for the delete warning); 0 on error. */
  relationCount(id: string): Observable<number> {
    return this.relations(id).pipe(map((rows) => rows.length));
  }

  /**
   * Records a relationship (PUT /v8/contacts/{id}/relations): `contactId` takes the type's
   * `labelFrom` side, `otherContactId` its `labelTo` side — the caller swaps the two when the user
   * picked the reverse label. Errors are passed through (not swallowed) so the caller can show the
   * server's message; a duplicate, a self-relation and an unknown type are rejected server-side.
   */
  addRelation(contactId: string, otherContactId: string, typeId: string, note: string): Observable<ContactRelation> {
    const url = `${CONTACTS_V8}/${encodeURIComponent(contactId)}/relations`;
    return this.write(this.http.put<ContactRelationDto>(url, { otherContactId, typeId, note }))
      .pipe(map((dto) => toContactRelation(dto)));
  }

  /** Updates a relationship's note (PUT /v8/contacts/{id}/relations/{relationId}). */
  updateRelationNote(contactId: string, relationId: string, note: string): Observable<unknown> {
    const url = `${CONTACTS_V8}/${encodeURIComponent(contactId)}/relations/${encodeURIComponent(relationId)}`;
    return this.write(this.http.put(url, { note }));
  }

  /** Removes a relationship (DELETE /v8/contacts/{id}/relations/{relationId}). */
  removeRelation(contactId: string, relationId: string): Observable<unknown> {
    const url = `${CONTACTS_V8}/${encodeURIComponent(contactId)}/relations/${encodeURIComponent(relationId)}`;
    return this.write(this.http.delete(url));
  }

  /**
   * The configured relationship types (GET /v8/configuration/contact-relation-types), sorted by
   * sequence; `activeOnly` restricts them to the ones offered for new relationships. [] on error.
   */
  relationTypes(activeOnly = false): Observable<ContactRelationType[]> {
    let params = new HttpParams();
    if (activeOnly) { params = params.set('activeOnly', 'true'); }
    return this.http.get<Partial<ContactRelationType>[]>(RELATION_TYPES_V8, { params }).pipe(
      map((rows) => (rows ?? []).map(toContactRelationType)
        .sort((a, b) => (a.sequenceNumber - b.sequenceNumber) || a.name.localeCompare(b.name))),
      catchError(() => of([])),
    );
  }

  // ----- Etiketten (contact tags) -----

  /** The contact's labels (GET /v5/contacts/{id}/tags); [] on error. */
  tags(id: string): Observable<ContactTag[]> {
    return this.http.get<TagDto[]>(`${CONTACTS_V5}/${encodeURIComponent(id)}/tags`).pipe(
      map((rows) => (rows ?? []).filter((t) => t.name).map((t) => ({ id: t.id, name: t.name!, value: t.tagValue ?? '' }))),
      catchError(() => of([])),
    );
  }

  private tagTemplates$?: Observable<string[]>;

  /** The configured contact-label templates (option group address.tags). Cached app-wide. */
  tagTemplates(): Observable<string[]> {
    this.tagTemplates$ ??= this.http.get<{ value?: string }[]>(TAG_TEMPLATES_V7).pipe(
      map((rows) => [...new Set((rows ?? []).map((o) => (o.value ?? '').trim()).filter(Boolean))]
        .sort((a, b) => a.localeCompare(b))),
      catchError(() => of([])),
      shareReplay(1),
    );
    return this.tagTemplates$;
  }

  private multiValueTags$?: Observable<MultiValueTagDef[]>;

  /** The configured list-label ("multi-value") definitions for contacts. Cached app-wide. */
  multiValueTags(): Observable<MultiValueTagDef[]> {
    this.multiValueTags$ ??= this.http.get<MultiValueTagDto[]>(MV_TAGS_V7).pipe(
      map((rows) => (rows ?? [])
        .filter((t) => t.tagName)
        .map((t) => ({ tagName: t.tagName!, values: (t.values ?? []).filter(Boolean) }))),
      catchError(() => of([])),
      shareReplay(1),
    );
    return this.multiValueTags$;
  }

  /**
   * Sets a label on a contact (PUT /v5/contacts/{id}/tags). For a list label pass `tagValue`; the
   * server updates the value in place when the label is already set (setTag by name).
   */
  addTag(contactId: string, name: string, tagValue?: string): Observable<unknown> {
    const body: Record<string, string> = { name };
    if (tagValue != null) {
      body['tagValue'] = tagValue;
    }
    return this.write(this.http.put(`${CONTACTS_V5}/${encodeURIComponent(contactId)}/tags`, body));
  }

  /** Removes a label by its tag id (DELETE /v5/contacts/tags/{tagId}). */
  removeTag(tagId: string): Observable<unknown> {
    return this.write(this.http.delete(`${CONTACTS_V5}/tags/${encodeURIComponent(tagId)}`));
  }

  // ----- Dublettenprüfung -----

  /**
   * Existing contacts similar to a contact about to be created (POST /v1/contacts/similar), best
   * match first. Mirrors the desktop: without a zip code there is no check (the server returns
   * nothing); only matches with a similarity of at least 0.85 are returned. [] on error, so a failed
   * check never blocks saving.
   */
  similar(data: ContactData): Observable<SimilarContact[]> {
    if (!(data.zipCode ?? '').trim()) {
      return of([]);
    }
    // Only the compared fields — the v1 POJO does not know every v2 field.
    const body = {
      name: data.name ?? '', firstName: data.firstName ?? '', company: data.company ?? '',
      street: data.street ?? '', streetNumber: data.streetNumber ?? '',
      zipCode: data.zipCode ?? '', city: data.city ?? '',
    };
    return this.http.post<SimilarContactDto[]>(`${CONTACTS_V1}/similar`, body).pipe(
      map((rows) => (rows ?? [])
        .map((r) => ({ r, sim: contactSimilarity(r, body) }))
        .filter((x) => x.sim >= SIMILARITY_THRESHOLD)
        .sort((a, b) => b.sim - a.sim)
        .map(({ r, sim }) => ({
          id: r.id,
          displayName: displayNameOf(r.company ?? '', r.firstName ?? '', r.name ?? ''),
          addressLine: [
            [r.street, r.streetNumber].map((v) => (v ?? '').trim()).filter(Boolean).join(' '),
            cityLine(r.zipCode ?? '', r.city ?? ''),
          ].filter(Boolean).join(', '),
          similarity: sim,
        }))),
      catchError(() => of([])),
    );
  }

  /** Wraps a write call with the shared `saving` flag, keeping the server's error for the caller. */
  private write<T>(call: Observable<T>): Observable<T> {
    return defer(() => {
      this.saving.set(true);
      return call;
    }).pipe(finalize(() => this.saving.set(false)));
  }
}

type SimilarityFields = Pick<SimilarContactDto, 'name' | 'firstName' | 'street' | 'streetNumber' | 'zipCode' | 'city'>;

/**
 * Average Jaro-Winkler similarity over first name, name, street, number, zip code and city — the
 * same score as AddressService.calculateSimilarity on the server (blank values count as "").
 */
function contactSimilarity(a: SimilarityFields, b: SimilarityFields): number {
  const keys: (keyof SimilarityFields)[] = ['firstName', 'name', 'street', 'streetNumber', 'zipCode', 'city'];
  const sum = keys.reduce((acc, k) => acc + jaroWinkler(nonEmpty(a[k]), nonEmpty(b[k])), 0);
  return sum / keys.length;
}

function nonEmpty(s: string | null | undefined): string {
  return s == null || !s.trim() ? '' : s;
}

/** Port of org.jlawyer.text.similarity.JaroWinkler.jaroWinklerDistance (scaling factor 0.1). */
function jaroWinkler(s1: string, s2: string): number {
  if (s1 === s2) { return 1; }
  const l1 = s1.length, l2 = s2.length;
  if (l1 === 0 || l2 === 0) { return 0; }
  const matchDistance = Math.trunc(Math.max(l1, l2) / 2) - 1;
  const m1 = new Array<boolean>(l1).fill(false);
  const m2 = new Array<boolean>(l2).fill(false);
  let matches = 0;
  for (let i = 0; i < l1; i++) {
    const start = Math.max(0, i - matchDistance);
    const end = Math.min(i + matchDistance + 1, l2);
    for (let j = start; j < end; j++) {
      if (m2[j] || s1.charAt(i) !== s2.charAt(j)) { continue; }
      m1[i] = true;
      m2[j] = true;
      matches++;
      break;
    }
  }
  if (matches === 0) { return 0; }
  let k = 0, transpositions = 0;
  for (let i = 0; i < l1; i++) {
    if (!m1[i]) { continue; }
    while (!m2[k]) { k++; }
    if (s1.charAt(i) !== s2.charAt(k)) { transpositions++; }
    k++;
  }
  transpositions = Math.trunc(transpositions / 2);
  const jaro = (matches / l1 + matches / l2 + (matches - transpositions) / matches) / 3;
  let prefix = 0;
  for (let i = 0; i < Math.min(4, l1, l2); i++) {
    if (s1.charAt(i) === s2.charAt(i)) { prefix++; } else { break; }
  }
  return jaro + prefix * 0.1 * (1 - jaro);
}

function toContactRelation(dto: ContactRelationDto): ContactRelation {
  return {
    id: dto.id,
    label: dto.label ?? '',
    typeId: dto.typeId ?? '',
    typeName: dto.typeName ?? '',
    symmetric: !!dto.symmetric,
    color: rgbHex(dto.color),
    note: dto.note ?? '',
    creationDate: isoDate(dto.creationDate),
    createdBy: dto.createdBy ?? '',
    otherContactId: dto.otherContactId ?? '',
    otherContactName: dto.otherContactName ?? '',
    otherContactCompany: dto.otherContactCompany ?? '',
    otherContactCity: dto.otherContactCity ?? '',
  };
}

function toContactDocument(dto: AddressDocDto): ContactDocument {
  return {
    id: dto.id,
    name: dto.name,
    date: isoDate(dto.creationDate),
    changeDate: isoDate(dto.changeDate),
    size: formatBytes(dto.size),
    sizeBytes: dto.size ?? 0,
    ext: extensionOf(dto.name),
  };
}

/** Strips a trailing "[Zone]" suffix from an ISO timestamp (e.g. "…Z[UTC]" -> "…Z"). */
function isoDate(value: string | null | undefined): string {
  return value ? value.replace(/\[.*\]$/, '') : '';
}

/** Packed-RGB int colour (java.awt.Color(int) argument) to CSS hex; '' for null/undefined. */
function rgbHex(value: number | undefined | null): string {
  if (value == null) { return ''; }
  return '#' + (value & 0xffffff).toString(16).padStart(6, '0');
}

function extensionOf(name: string): string {
  const dot = name.lastIndexOf('.');
  return dot > -1 && dot < name.length - 1 ? name.slice(dot + 1).toUpperCase() : '';
}

function formatBytes(bytes: number): string {
  if (!bytes) { return '0 B'; }
  if (bytes < 1024) { return `${bytes} B`; }
  if (bytes < 1024 * 1024) { return `${Math.round(bytes / 1024)} KB`; }
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function contactType(company: string | null | undefined): ContactType {
  return (company ?? '').trim() ? 'company' : 'person';
}

function personName(firstName: string, name: string): string {
  const first = (firstName ?? '').trim();
  const last = (name ?? '').trim();
  if (first && last) {
    return `${last}, ${first}`;
  }
  return last || first;
}

function displayNameOf(company: string, firstName: string, name: string): string {
  const c = (company ?? '').trim();
  return c || personName(firstName, name) || '—';
}

function initialsOf(display: string): string {
  return display
    .replace(/[,]/g, ' ')
    .split(/\s+/)
    .map((w) => w.match(/[a-z0-9]/i)?.[0] ?? '')
    .filter(Boolean)
    .slice(0, 2)
    .join('')
    .toUpperCase();
}

function cityLine(zipCode: string, city: string): string {
  return [zipCode, city].map((s) => (s ?? '').trim()).filter(Boolean).join(' ');
}

function toOverview(dto: ContactListDto): ContactOverview {
  const displayName = displayNameOf(dto.company, dto.firstName, dto.name);
  const place = cityLine(dto.zipCode, dto.city);
  return {
    id: dto.id,
    type: contactType(dto.company),
    displayName,
    subtitle: place || (dto.email ?? '').trim() || (dto.phone ?? '').trim(),
    city: dto.city ?? '',
    zipCode: dto.zipCode ?? '',
    email: dto.email ?? '',
    phone: dto.phone ?? '',
    initials: initialsOf(displayName) || '#',
  };
}

function field(key: string, value: string | null | undefined, icon?: string, href?: string): ContactField | null {
  const v = (value ?? '').trim();
  if (!v) {
    return null;
  }
  return href ? { key, value: v, icon, href: href + v } : { key, value: v, icon };
}

/** A label/value pair, or null when the value is empty (filtered out of a section). */
function kv(labelKey: string, value: string | null | undefined): ContactKV | null {
  const v = (value ?? '').trim();
  return v ? { labelKey, value: v } : null;
}

/** Builds a section from label/value candidates, dropping empties; null when the section is empty. */
function section(key: string, fields: (ContactKV | null)[]): ContactSection | null {
  const kept = fields.filter((f): f is ContactKV => f !== null);
  return kept.length ? { key, fields: kept } : null;
}

/** Renders a 0/1 "short" flag as a localized-ish "ja", or null when unset. */
function flag(labelKey: string, value: number | undefined): ContactKV | null {
  return value === 1 ? { labelKey, value: 'ja' } : null;
}

const AMOUNT_FORMAT = new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' });

/** Renders a deductible amount (formatted as EUR) when its 0/1 flag is set and the amount is non-zero. */
function amount(labelKey: string, flagValue: number | undefined, value: number | null | undefined): ContactKV | null {
  return flagValue === 1 && value ? { labelKey, value: AMOUNT_FORMAT.format(value) } : null;
}

function toDetail(dto: ContactDto): ContactDetail {
  const type = contactType(dto.company ?? '');
  const honorific = [dto.salutation, dto.title].map((s) => (s ?? '').trim()).filter(Boolean).join(' ');

  const channels = [
    field('phone', dto.phone, 'phone', 'tel:'),
    field('mobile', dto.mobile, 'phone', 'tel:'),
    field('fax', dto.fax, 'phone'),
    field('email', dto.email, 'mail', 'mailto:'),
    field('emailHome', dto.emailHome, 'mail', 'mailto:'),
    field('emailMisc', dto.emailMisc, 'mail', 'mailto:'),
    field('website', dto.website, 'globe'),
    field('beaSafeId', dto.beaSafeId, 'shield'),
  ].filter((f): f is ContactField => f !== null);

  const streetLine = [dto.street, dto.streetNumber].map((s) => (s ?? '').trim()).filter(Boolean).join(' ');
  const addressLines = [
    streetLine, (dto.adjunct ?? '').trim(), (dto.district ?? '').trim(),
    cityLine(dto.zipCode ?? '', dto.city ?? ''), (dto.state ?? '').trim(), (dto.country ?? '').trim(),
  ].filter(Boolean);

  // Grouped sections — each dropped entirely when it has no populated field.
  const sections = [
    section('person', [
      kv('firstName2', dto.firstName2),
      kv('birthName', dto.birthName),
      kv('birthDate', dto.birthDate),
      kv('placeOfBirth', dto.placeOfBirth),
      kv('dateOfDeath', dto.dateOfDeath),
      kv('nationality', dto.nationality),
      kv('profession', dto.profession),
      kv('role', dto.role),
      kv('degreePrefix', dto.degreePrefix),
      kv('degreeSuffix', dto.degreeSuffix),
      kv('initials', dto.initials),
    ]),
    section('organisation', [
      kv('department', dto.department),
      kv('legalForm', dto.legalForm),
      kv('companyRegistrationNumber', dto.companyRegistrationNumber),
      kv('companyRegistrationCourt', dto.companyRegistrationCourt),
      kv('vatId', dto.vatId),
      kv('tin', dto.tin),
    ]),
    section('bank', [
      kv('bankName', dto.bankName),
      kv('bankCode', dto.bankCode),
      kv('bankAccount', dto.bankAccount),
      kv('bankAccountOwner', dto.bankAccountOwner),
      kv('sepaReference', dto.sepaReference),
      kv('sepaSince', dto.sepaSince),
      kv('leitwegId', dto.leitwegId),
    ]),
    section('insurance', [
      flag('legalProtection', dto.legalProtection),
      kv('insuranceName', dto.insuranceName),
      kv('insuranceNumber', dto.insuranceNumber),
      kv('insurant', dto.insurant),
      flag('deductible', dto.deductible),
      amount('deductibleAmount', dto.deductible, dto.deductibleAmount),
      flag('trafficLegalProtection', dto.trafficLegalProtection),
      kv('trafficInsuranceName', dto.trafficInsuranceName),
      kv('trafficInsuranceNumber', dto.trafficInsuranceNumber),
      kv('trafficInsurant', dto.trafficInsurant),
      flag('trafficDeductible', dto.trafficDeductible),
      amount('trafficDeductibleAmount', dto.trafficDeductible, dto.trafficDeductibleAmount),
      flag('motorLegalProtection', dto.motorLegalProtection),
      kv('motorInsuranceName', dto.motorInsuranceName),
      kv('motorInsuranceNumber', dto.motorInsuranceNumber),
      kv('motorInsurant', dto.motorInsurant),
      flag('motorDeductible', dto.motorDeductible),
      amount('motorDeductibleAmount', dto.motorDeductible, dto.motorDeductibleAmount),
      flag('taxDeduction', dto.taxDeduction),
    ]),
    section('letter', [
      kv('salutationField', dto.salutation),
      kv('titleInAddress', dto.titleInAddress),
      kv('complimentaryClose', dto.complimentaryClose),
    ]),
    section('custom', [
      kv('custom1', dto.custom1),
      kv('custom2', dto.custom2),
      kv('custom3', dto.custom3),
    ]),
    section('externalIds', [
      kv('externalId', dto.externalId),
      kv('externalId2', dto.externalId2),
      kv('externalId3', dto.externalId3),
      kv('externalId4', dto.externalId4),
      kv('externalId5', dto.externalId5),
    ]),
  ].filter((s): s is ContactSection => s !== null);

  return {
    id: dto.id,
    type,
    displayName: displayNameOf(dto.company ?? '', dto.firstName ?? '', dto.name ?? ''),
    honorific,
    company: (dto.company ?? '').trim(),
    department: (dto.department ?? '').trim(),
    channels,
    addressLines,
    sections,
    notice: (dto.notice ?? '').trim(),
  };
}
