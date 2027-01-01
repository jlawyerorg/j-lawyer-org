import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_ROOT } from '../core/api';
import { DocumentsService } from '../documents/documents.service';

const SEARCH_BASE = `${API_ROOT}/v8/search`;

/** The result groups in display order; each is searched on its own. */
export const SEARCH_GROUPS = ['cases', 'archived', 'invoices', 'events', 'contacts', 'documents'] as const;
export type SearchGroup = (typeof SEARCH_GROUPS)[number];

/** Most results requested per group; a full list means that there may be more. */
export const MAX_RESULTS: Record<SearchGroup, number> = {
  cases: 100, archived: 100, invoices: 100, events: 100, contacts: 100, documents: 50,
};

/** One result of any kind, reduced to what the list shows and where it leads. */
export interface SearchResult {
  id: string;
  title: string;
  /** Secondary line, already without empty parts. */
  details: string[];
  link: string[];
  queryParams?: Record<string, string>;
  /** i18n key of the calendar entry type. */
  typeKey?: string;
  date?: Date;
  /** Whether the time of {@link date} is meaningful (appointments only). */
  timed?: boolean;
  amount?: number;
  currency?: string;
}

interface CaseDto { id: string; fileNumber?: string; name?: string; reason?: string; }
interface ContactDto { id: string; company?: string; name?: string; firstName?: string; zipCode?: string; city?: string; }
interface EventDto {
  id: string; type: string; summary?: string; begin: number; caseId?: string; caseFileNumber?: string; caseName?: string;
}
interface InvoiceDto {
  id: string; invoiceNumber?: string; name?: string; type?: string; status?: string; created?: number;
  totalGross?: number; currency?: string; caseId: string; caseFileNumber?: string; caseName?: string;
}

/**
 * Global search over cases, contacts, open calendar entries, invoices and documents
 * (GET /v8/search/*), covering the same fields as the desktop client's GlobalSearchDialog.
 */
@Injectable({ providedIn: 'root' })
export class GlobalSearchService {
  private readonly http = inject(HttpClient);
  private readonly documents = inject(DocumentsService);

  search(group: SearchGroup, query: string): Observable<SearchResult[]> {
    switch (group) {
      case 'cases': return this.get<CaseDto>(group, 'cases', query, { archived: 'false' }).pipe(map((r) => r.map(fromCase)));
      case 'archived': return this.get<CaseDto>(group, 'cases', query, { archived: 'true' }).pipe(map((r) => r.map(fromCase)));
      case 'contacts': return this.get<ContactDto>(group, 'contacts', query).pipe(map((r) => r.map(fromContact)));
      case 'events': return this.get<EventDto>(group, 'events', query).pipe(map((r) => r.map(fromEvent)));
      case 'invoices': return this.get<InvoiceDto>(group, 'invoices', query).pipe(map((r) => r.map(fromInvoice)));
      case 'documents': return this.documents.searchFulltext(query, MAX_RESULTS.documents).pipe(
        map((hits) => hits.map((h) => ({
          id: h.id,
          title: h.fileName,
          details: parts(joined(h.archiveFileNumber, h.archiveFileName)),
          link: ['/cases', h.archiveFileId],
          queryParams: { doc: h.id },
        }))),
      );
    }
  }

  private get<T>(group: SearchGroup, path: string, query: string, extra: Record<string, string> = {}): Observable<T[]> {
    const params = new HttpParams({ fromObject: { query, limit: String(MAX_RESULTS[group]), ...extra } });
    return this.http.get<T[]>(`${SEARCH_BASE}/${path}`, { params }).pipe(map((rows) => rows ?? []));
  }
}

function joined(...values: (string | undefined)[]): string {
  return parts(...values).join(' ');
}

function parts(...values: (string | undefined)[]): string[] {
  return values.map((v) => (v ?? '').trim()).filter(Boolean);
}

function fromCase(c: CaseDto): SearchResult {
  return { id: c.id, title: joined(c.fileNumber, c.name), details: parts(c.reason), link: ['/cases', c.id] };
}

function fromContact(c: ContactDto): SearchResult {
  const person = parts(c.name, c.firstName).join(', ');
  const company = (c.company ?? '').trim();
  return {
    id: c.id,
    title: person || company || '—',
    details: parts(person ? company : '', joined(c.zipCode, c.city)),
    link: ['/contacts', c.id],
  };
}

function fromEvent(e: EventDto): SearchResult {
  return {
    id: e.id,
    title: e.summary || '—',
    details: parts(joined(e.caseFileNumber, e.caseName)),
    link: e.caseId ? ['/cases', e.caseId] : ['/calendar'],
    queryParams: e.caseId ? { tab: 'deadlines' } : undefined,
    typeKey: `search.eventType.${e.type}`,
    date: e.begin ? new Date(e.begin) : undefined,
    timed: e.type === 'event',
  };
}

function fromInvoice(i: InvoiceDto): SearchResult {
  return {
    id: i.id,
    title: joined(i.invoiceNumber, i.type) || i.name || '—',
    details: parts(i.name, joined(i.caseFileNumber, i.caseName), i.status),
    link: ['/cases', i.caseId],
    queryParams: { tab: 'finance' },
    date: i.created ? new Date(i.created) : undefined,
    amount: i.totalGross ?? undefined,
    currency: i.currency,
  };
}
