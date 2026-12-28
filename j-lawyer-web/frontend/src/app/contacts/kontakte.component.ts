import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { DocumentPreviewComponent } from '../shared/document-preview.component';
import { DocumentContentService } from '../shared/document-content.service';
import { fileKind, fileKindIcon, PreviewDoc, previewKindOf } from '../shared/document-preview.models';
import { firstValueFrom, forkJoin, Observable } from 'rxjs';
import { PinsService } from '../shell/pins.service';
import { ContactsService } from './contacts.service';
import { ContactEditorComponent } from './contact-editor.component';
import { ContactRelationEditorComponent } from './contact-relation-editor.component';
import { LabelEditorComponent, LabelValue } from '../shared/label-editor.component';
import { MultiValueTagDef } from '../akten/case.models';
import {
  ContactCase, ContactData, ContactDetail, ContactDocSortKey, ContactDocument, ContactFilter,
  ContactRelation, ContactRelationWrite, ContactTag,
} from './contact.models';
import { CustomField, CustomFieldsService } from '../settings/custom-fields.service';

type ContactTab = 'overview' | 'cases' | 'relations' | 'documents';

/**
 * Kontakte (Adressen) module — responsive master-detail mirroring the Akten module: a
 * server-paginated, filtered and searched contact list (infinite scroll) plus a lazily
 * loaded contact detail (contact channels, address, further fields). Data comes from the
 * real REST API via ContactsService.
 */
@Component({
  selector: 'jl-kontakte',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, DatePipe, RouterLink, DocumentPreviewComponent, ContactEditorComponent,
    ContactRelationEditorComponent, LabelEditorComponent],
  template: `
    <div class="master-detail" [class.show-detail]="selectedId()">
      <!-- Kontaktliste -->
      <section class="list">
        <header class="list-head">
          <h1>{{ 'kontakte.title' | transloco }}</h1>
          <span class="count">{{ cases.total() }}</span>
          <button type="button" class="btn-primary" (click)="openCreate()">
            <jl-icon name="plus" [size]="14" />{{ 'kontakte.new' | transloco }}
          </button>
        </header>

        <div class="filters" role="tablist">
          @for (f of filters; track f) {
            <button type="button" class="chip" [class.on]="filter() === f" (click)="setFilter(f)">
              {{ 'kontakte.filter.' + f | transloco }}
            </button>
          }
        </div>

        <label class="search">
          <jl-icon name="search" [size]="14" />
          <input type="search" [placeholder]="'kontakte.searchContacts' | transloco"
                 [value]="search()" (input)="onSearch($any($event.target).value)" />
        </label>

        <div class="rows" (scroll)="onScroll($event)">
          @if (cases.listLoading() && cases.overviews().length === 0) {
            <p class="muted loading">{{ 'kontakte.loading' | transloco }}</p>
          } @else if (cases.listError() && cases.overviews().length === 0) {
            <p class="empty">
              {{ 'kontakte.error' | transloco }}
              <button type="button" class="btn-retry" (click)="cases.reload()">{{ 'kontakte.retry' | transloco }}</button>
            </p>
          } @else {
            @for (c of cases.overviews(); track c.id) {
              <button type="button" class="row" [class.sel]="c.id === selectedId()" (click)="select(c.id)">
                <span class="av" [class]="c.type">{{ c.initials }}</span>
                <span class="name">{{ c.displayName }}</span>
                <span class="sub">{{ c.subtitle || '—' }}</span>
                <span class="r-right">
                  <span class="pill" [class]="c.type">{{ 'kontakte.type.' + c.type | transloco }}</span>
                </span>
              </button>
            } @empty {
              <p class="empty">{{ 'kontakte.empty' | transloco }}</p>
            }
            @if (cases.listLoading() && cases.overviews().length > 0) {
              <p class="muted loading more">{{ 'kontakte.loadingMore' | transloco }}</p>
            }
          }
        </div>
      </section>

      <!-- Kontaktdetail -->
      <section class="detail">
        @if (detailLoading()) {
          <p class="muted detail-empty">{{ 'kontakte.loading' | transloco }}</p>
        } @else {
          @if (selected(); as c) {
          <div class="detail-head">
            <button type="button" class="back" (click)="clearSelection()">‹ {{ 'kontakte.back' | transloco }}</button>
            <div class="crumbs">{{ 'kontakte.title' | transloco }} › <b>{{ c.displayName }}</b></div>
            <div class="title-row">
              <span class="av lg" [class]="c.type">{{ initials(c.displayName) }}</span>
              <h2>{{ c.displayName }}</h2>
              <span class="pill" [class]="c.type">{{ 'kontakte.type.' + c.type | transloco }}</span>
              <button type="button" class="pin-toggle" [class.on]="pins.isPinned('contact', c.id)"
                      (click)="togglePin(c)"
                      [title]="(pins.isPinned('contact', c.id) ? 'pins.unpinItem' : 'pins.pinItem') | transloco">
                <jl-icon name="pushpin" [size]="16" />
              </button>
              <span class="head-actions">
                <button type="button" class="hbtn" (click)="openEdit()" [title]="'kontakte.editContact' | transloco">
                  <jl-icon name="edit" [size]="15" /> {{ 'kontakte.edit' | transloco }}
                </button>
                <button type="button" class="hbtn danger" (click)="confirmDelete(c)" [title]="'kontakte.deleteContact' | transloco">
                  <jl-icon name="trash" [size]="15" />
                </button>
              </span>
            </div>
            <div class="meta">
              @if (c.company) { <span><span class="k">{{ 'kontakte.field.company' | transloco }}</span> <b>{{ c.company }}</b></span> }
              @if (c.department) { <span><span class="k">{{ 'kontakte.field.department' | transloco }}</span> <b>{{ c.department }}</b></span> }
            </div>
            <div class="tabs" role="tablist">
              @for (t of tabs; track t) {
                <button type="button" class="tab" [class.on]="activeTab() === t" (click)="selectTab(t)">
                  {{ 'kontakte.tabs.' + t | transloco }}
                </button>
              }
            </div>
          </div>

          <div class="detail-body">
            @if (activeTab() === 'overview') {
              <div class="grid">
                <!-- Notiz (meist wichtig, daher oben) -->
                @if (c.notice) {
                  <div class="card full">
                    <div class="card-h"><h3>{{ 'kontakte.note' | transloco }}</h3></div>
                    <div class="card-b"><p class="note">{{ c.notice }}</p></div>
                  </div>
                }

                <!-- Etiketten (plain labels + list labels), as on the case detail -->
                <div class="card full">
                  <div class="card-h"><h3>{{ 'kontakte.tags.title' | transloco }}</h3></div>
                  <div class="card-b">
                    @if (contactTags() === null) {
                      <p class="muted">{{ 'kontakte.loading' | transloco }}</p>
                    } @else {
                      <jl-label-editor [labels]="tagLabels()" [singleDict]="tagTemplates()" [listDefs]="multiTagDefs()"
                                       [disabled]="tagBusy()" (changed)="onTagsChanged($event)" />
                      @if (tagError()) { <p class="up-error">{{ 'kontakte.tags.error' | transloco }}</p> }
                    }
                  </div>
                </div>

                <!-- Kontaktkanäle -->
                @if (c.channels.length) {
                  <div class="card">
                    <div class="card-h"><h3>{{ 'kontakte.channels' | transloco }}</h3></div>
                    <div class="card-b">
                      @for (f of c.channels; track f.key) {
                        <div class="field">
                          <jl-icon [name]="f.icon || 'more'" [size]="15" />
                          <span class="fx">
                            <span class="fk">{{ 'kontakte.field.' + f.key | transloco }}</span>
                            @if (f.href) {
                              <a class="fv" [href]="f.href">{{ f.value }}</a>
                            } @else {
                              <span class="fv">{{ f.value }}</span>
                            }
                          </span>
                        </div>
                      }
                    </div>
                  </div>
                }

                <!-- Anschrift -->
                @if (c.addressLines.length) {
                  <div class="card">
                    <div class="card-h"><h3>{{ 'kontakte.address' | transloco }}</h3></div>
                    <div class="card-b">
                      <div class="field">
                        <jl-icon name="pin" [size]="15" />
                        <span class="fx addr">
                          @for (line of c.addressLines; track $index) {
                            <span class="fv">{{ line }}</span>
                          }
                        </span>
                      </div>
                    </div>
                  </div>
                }

                <!-- Gruppierte Detailabschnitte (Person, Organisation, Bank, Versicherung, …) -->
                @for (s of c.sections; track s.key) {
                  <div class="card">
                    <div class="card-h"><h3>{{ 'kontakte.section.' + s.key | transloco }}</h3></div>
                    <div class="card-b">
                      <dl class="kv">
                        @for (f of s.fields; track f.labelKey) {
                          <dt>{{ 'kontakte.field.' + f.labelKey | transloco }}</dt><dd>{{ f.value }}</dd>
                        }
                      </dl>
                    </div>
                  </div>
                }

                @if (addressCustomFields().length) {
                  <div class="card">
                    <div class="card-h"><h3>{{ 'kontakte.editor.group.custom' | transloco }}</h3></div>
                    <div class="card-b">
                      <dl class="kv">
                        @for (cf of addressCustomFields(); track cf.key) {
                          <dt>{{ cf.label }}</dt><dd>{{ cfVal(cf.key) || '—' }}</dd>
                        }
                      </dl>
                    </div>
                  </div>
                }

                @if (!c.channels.length && !c.addressLines.length && !c.sections.length && !c.notice) {
                  <p class="muted">{{ 'kontakte.noDetails' | transloco }}</p>
                }
              </div>
            } @else if (activeTab() === 'cases') {
              <div class="card full">
                <div class="card-h">
                  <h3>{{ 'kontakte.cases.title' | transloco }}</h3>
                  @if (contactCases()?.length) { <span class="card-count">{{ contactCases()!.length }}</span> }
                </div>
                <div class="card-b">
                  @if (casesLoading()) {
                    <p class="muted">{{ 'kontakte.loading' | transloco }}</p>
                  } @else if (casesError()) {
                    <p class="muted">
                      {{ 'kontakte.error' | transloco }}
                      <button type="button" class="btn-retry" (click)="loadCases()">{{ 'kontakte.retry' | transloco }}</button>
                    </p>
                  } @else {
                    @for (cs of contactCases()!; track cs.id) {
                      <a class="case-row" [routerLink]="['/cases', cs.id]">
                        <jl-icon name="cases" [size]="16" />
                        <span class="cx">
                          <span class="cn">{{ cs.name }}</span>
                          <span class="cmeta">{{ cs.fileNumber }}{{ cs.reason ? ' · ' + cs.reason : '' }}</span>
                        </span>
                        @if (cs.role) {
                          <span class="role-badge" [style.background]="cs.roleColor || null"
                                [style.color]="cs.roleColor ? contrastOn(cs.roleColor) : null">{{ cs.role }}</span>
                        }
                        <span class="cdate">{{ cs.dateChanged | date: 'dd.MM.yyyy' }}</span>
                      </a>
                    } @empty {
                      <p class="muted">{{ 'kontakte.cases.empty' | transloco }}</p>
                    }
                  }
                </div>
              </div>
            } @else if (activeTab() === 'relations') {
              <div class="card full rel-card">
                <div class="card-h">
                  <h3>{{ 'kontakte.relations.title' | transloco }}</h3>
                  @if (contactRelations()?.length) { <span class="card-count">{{ contactRelations()!.length }}</span> }
                  <button type="button" class="add-btn" (click)="openAddRelation()">
                    <jl-icon name="plus" [size]="14" /> {{ 'kontakte.relations.add' | transloco }}
                  </button>
                </div>
                <div class="card-b">
                  @if (relationsLoading()) {
                    <p class="muted">{{ 'kontakte.loading' | transloco }}</p>
                  } @else if (relationsError()) {
                    <p class="muted">
                      {{ 'kontakte.error' | transloco }}
                      <button type="button" class="btn-retry" (click)="loadRelations()">{{ 'kontakte.retry' | transloco }}</button>
                    </p>
                  } @else {
                    @if (relationOpError()) { <p class="up-error">{{ relationOpError() }}</p> }
                    @for (r of contactRelations()!; track r.id) {
                      <div class="rel">
                        <span class="rel-bar" [style.background]="r.color || null"></span>
                        <button type="button" class="rel-main" (click)="openRelated(r)" [title]="'kontakte.relations.open' | transloco">
                          <span class="rl">{{ r.label }}</span>
                          <span class="rn">{{ r.otherContactName || '—' }}</span>
                          @if (relationMeta(r)) { <span class="rmeta">{{ relationMeta(r) }}</span> }
                          @if (r.note) { <span class="rnote">{{ r.note }}</span> }
                        </button>
                        <span class="rel-actions">
                          <button type="button" class="rel-btn" (click)="openEditRelation(r)"
                                  [title]="'kontakte.relations.edit' | transloco">
                            <jl-icon name="edit" [size]="14" />
                          </button>
                          <button type="button" class="rel-btn danger" [disabled]="relationRemoving() === r.id"
                                  (click)="confirmRemoveRelation(r)" [title]="'kontakte.relations.remove' | transloco">
                            <jl-icon name="trash" [size]="14" />
                          </button>
                        </span>
                      </div>
                    } @empty {
                      <p class="muted">{{ 'kontakte.relations.none' | transloco }}</p>
                    }
                  }
                </div>
              </div>
            } @else if (activeTab() === 'documents') {
              <div class="card full docs-card">
                <div class="card-h">
                  <h3>{{ 'kontakte.documents' | transloco }}</h3>
                  @if (contactDocs()?.length) { <span class="card-count">{{ contactDocs()!.length }}</span> }
                </div>
                <div class="doc-tools">
                  <div class="doc-search">
                    <jl-icon name="search" [size]="14" />
                    <input type="search" [value]="docSearch()" [placeholder]="'kontakte.docs.searchPlaceholder' | transloco"
                           (input)="docSearch.set($any($event.target).value)" />
                    @if (docSearch()) { <button type="button" class="clear" (click)="docSearch.set('')" aria-label="clear">✕</button> }
                  </div>
                  <div class="doc-sort">
                    <span class="sort-label">{{ 'kontakte.docs.sortBy' | transloco }}</span>
                    @for (s of docSortKeys; track s) {
                      <button type="button" class="sort-btn" [class.on]="docSort().key === s" (click)="toggleSort(s)">
                        {{ 'kontakte.docs.sort.' + s | transloco }}{{ sortArrow(s) }}
                      </button>
                    }
                  </div>
                </div>
                <div class="card-b">
                  <div class="dropzone" [class.over]="dragOver()" [class.busy]="docUploading()"
                       (dragover)="onDragOver($event)" (dragleave)="onDragLeave()" (drop)="onDrop($event)"
                       (click)="fileInput.click()">
                    <jl-icon name="download" [size]="18" />
                    <span>{{ (docUploading() ? 'kontakte.docs.uploading' : 'kontakte.docs.dropHint') | transloco }}</span>
                  </div>
                  <input #fileInput type="file" multiple hidden (change)="onUpload($event)" />
                  @if (docUploadError()) { <p class="up-error">{{ 'kontakte.docs.uploadError' | transloco }}</p> }
                  @if (docsLoading()) {
                    <p class="muted">{{ 'kontakte.loading' | transloco }}</p>
                  } @else if (docsError()) {
                    <p class="muted">
                      {{ 'kontakte.error' | transloco }}
                      <button type="button" class="btn-retry" (click)="loadDocuments()">{{ 'kontakte.retry' | transloco }}</button>
                    </p>
                  } @else {
                    @for (doc of visibleDocs(); track doc.id) {
                      <div class="doc doc-row" [class.previewable]="canPreview(doc)"
                           (click)="canPreview(doc) ? preview(doc) : download(doc)">
                        <span class="ftype" [class]="'kind-' + docKind(doc)" [title]="doc.ext || ''">
                          <jl-icon [name]="docIcon(doc)" [size]="16" />
                          <span class="ext-lbl">{{ doc.ext || '—' }}</span>
                        </span>
                        <span class="doc-main">
                          <span class="dn">{{ doc.name }}</span>
                          <span class="dmeta">{{ doc.date | date: 'dd.MM.yyyy' }} · {{ doc.size }}</span>
                        </span>
                        <span class="doc-actions">
                          @if (canPreview(doc)) {
                            <button type="button" class="doc-btn" (click)="$event.stopPropagation(); preview(doc)">
                              {{ 'kontakte.docs.preview' | transloco }}
                            </button>
                          }
                          <button type="button" class="doc-btn primary" (click)="$event.stopPropagation(); download(doc)">
                            <jl-icon name="download" [size]="14" />{{ 'kontakte.docs.download' | transloco }}
                          </button>
                          <button type="button" class="doc-btn danger" [disabled]="docDeleting() === doc.id"
                                  (click)="$event.stopPropagation(); confirmDeleteDoc(doc)"
                                  [title]="'kontakte.docs.delete' | transloco">
                            <jl-icon name="trash" [size]="14" />
                          </button>
                        </span>
                      </div>
                    } @empty {
                      <p class="muted">{{ (docSearch() ? 'kontakte.docs.noResults' : 'kontakte.docs.empty') | transloco }}</p>
                    }
                  }
                </div>
              </div>
            } @else {
              <p class="muted tab-todo">{{ 'kontakte.tabTodo' | transloco }}</p>
            }
          </div>
          } @else {
            <p class="empty detail-empty">{{ 'kontakte.selectHint' | transloco }}</p>
          }
        }
      </section>
    </div>

    <jl-document-preview [doc]="previewDoc()" (closed)="previewDoc.set(null)" />

    @if (editing(); as ed) {
      <jl-contact-editor [contact]="ed.contact"
                         (save)="onSave($event)" (remove)="onEditorDelete($event)" (close)="closeEditor()"
                         (openExisting)="onOpenExisting($event)" />
    }

    @if (relationDialog(); as rd) {
      <jl-contact-relation-editor [relation]="rd.relation" [saving]="relationSaving()" [error]="relationError()"
                                  (save)="saveRelation($event)" (close)="relationDialog.set(null)" />
    }
  `,
  styleUrl: './kontakte.component.css',
})
export class KontakteComponent {
  protected readonly cases = inject(ContactsService);
  private readonly customFieldsSvc = inject(CustomFieldsService);
  /** Configured (non-empty) custom fields for addresses (shown read-only in the detail). */
  protected readonly addressCustomFields = signal<CustomField[]>([]);
  /** Reads the selected contact's custom-field value by slot key. */
  protected cfVal(key: string): string {
    return (this.cases.rawSelected() as unknown as Record<string, string> | null)?.[key] ?? '';
  }
  protected readonly pins = inject(PinsService);
  private readonly content = inject(DocumentContentService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly transloco = inject(TranslocoService);

  protected readonly tabs: ContactTab[] = ['overview', 'cases', 'relations', 'documents'];
  protected readonly filters: ContactFilter[] = ['all', 'people', 'companies'];

  protected readonly filter = signal<ContactFilter>('all');
  protected readonly search = signal('');
  protected readonly activeTab = signal<ContactTab>('overview');
  protected readonly selectedId = signal<string | null>(null);
  protected readonly selected = signal<ContactDetail | null>(null);
  protected readonly detailLoading = signal(false);

  // Cases tab (lazy-loaded per contact): the cases the contact is involved in.
  protected readonly contactCases = signal<ContactCase[] | null>(null);
  protected readonly casesLoading = signal(false);
  protected readonly casesError = signal(false);

  // Relationships tab (lazy-loaded per contact): the contact's relationships + dialog state.
  protected readonly contactRelations = signal<ContactRelation[] | null>(null);
  protected readonly relationsLoading = signal(false);
  protected readonly relationsError = signal(false);
  /** Dialog state: null = closed; `relation` is the relationship whose note is edited (null = add). */
  protected readonly relationDialog = signal<{ relation: ContactRelation | null } | null>(null);
  protected readonly relationSaving = signal(false);
  /** The server's rejection message for a relationship write, shown in the dialog. */
  protected readonly relationError = signal<string | null>(null);
  /** The server's rejection message for a removal, shown in the section. */
  protected readonly relationOpError = signal<string | null>(null);
  /** Id of the relationship currently being removed (disables its row button), or null. */
  protected readonly relationRemoving = signal<string | null>(null);

  // Documents tab (lazy-loaded per contact): the contact's own attached documents + view state.
  protected readonly contactDocs = signal<ContactDocument[] | null>(null);
  protected readonly docsLoading = signal(false);
  protected readonly docsError = signal(false);
  protected readonly docSearch = signal('');
  protected readonly docSortKeys: ContactDocSortKey[] = ['name', 'date', 'size'];
  protected readonly docSort = signal<{ key: ContactDocSortKey; dir: 'asc' | 'desc' }>({ key: 'name', dir: 'asc' });
  protected readonly previewDoc = signal<PreviewDoc | null>(null);
  protected readonly docUploading = signal(false);
  protected readonly docUploadError = signal(false);
  protected readonly dragOver = signal(false);
  /** Id of the document currently being deleted (disables its row button), or null. */
  protected readonly docDeleting = signal<string | null>(null);

  // Etiketten: the contact's labels (null = loading) plus the configured templates/list labels.
  protected readonly contactTags = signal<ContactTag[] | null>(null);
  protected readonly tagTemplates = signal<string[]>([]);
  protected readonly multiTagDefs = signal<MultiValueTagDef[]>([]);
  protected readonly tagBusy = signal(false);
  protected readonly tagError = signal(false);
  /** The labels as the shared label editor expects them (name + value). */
  protected readonly tagLabels = computed<LabelValue[]>(() =>
    (this.contactTags() ?? []).map((t) => ({ name: t.name, value: t.value })));

  private autoSelected = false;
  private searchDebounce: ReturnType<typeof setTimeout> | null = null;
  /** Tab to open with the next selection (set when walking the relationship network). */
  private pendingTab: ContactTab | null = null;

  constructor() {
    this.cases.reload();
    this.cases.tagTemplates().subscribe((t) => this.tagTemplates.set(t));
    this.cases.multiValueTags().subscribe((m) => this.multiTagDefs.set(m));
    this.customFieldsSvc.labels('address').subscribe((l) => this.addressCustomFields.set(this.customFieldsSvc.configuredFields(l)));
    // A :id route param (deep link / pinned shortcut) selects that contact.
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const id = params.get('id');
      if (id) {
        this.autoSelected = true;
        if (id !== this.selectedId()) {
          this.select(id);
        }
      }
    });
    // On wide screens with no deep link, open the first contact once the list arrives (once only).
    effect(() => {
      const rows = this.cases.overviews();
      if (!this.autoSelected && rows.length && this.selectedId() === null && window.innerWidth > 680) {
        this.autoSelected = true;
        this.select(rows[0].id);
      }
    });
  }

  /** Toggles the current contact as a pinned shortcut in the header pin bar. */
  protected togglePin(c: ContactDetail): void {
    this.pins.toggle({ kind: 'contact', id: c.id, label: c.displayName });
  }

  /** Editor state: null = closed; `contact` is the raw DTO to edit (null when creating). */
  protected readonly editing = signal<{ contact: ContactData | null } | null>(null);

  protected openCreate(): void {
    this.editing.set({ contact: null });
  }

  /** Opens the editor for the current contact using its raw (writable) DTO. */
  protected openEdit(): void {
    const raw = this.cases.rawSelected();
    if (raw) {
      this.editing.set({ contact: raw });
    }
  }

  protected closeEditor(): void {
    this.editing.set(null);
  }

  /** Persists the working copy (create or update), then refreshes the list and reopens the detail. */
  protected onSave(data: ContactData): void {
    this.cases.save(data).subscribe({
      next: (saved) => {
        this.closeEditor();
        this.cases.reload();
        if (saved?.id) {
          this.select(saved.id);
        }
      },
      error: () => undefined, // keep the dialog open on failure
    });
  }

  /** "Vorhandenen öffnen" in the duplicate warning: discard the new contact and open the existing one. */
  protected onOpenExisting(id: string): void {
    this.closeEditor();
    this.router.navigate(['/contacts', id]);
  }

  /** Confirms and deletes the current contact directly from the detail header. */
  protected confirmDelete(c: ContactDetail): void {
    this.confirmDeleteById(c.id, c.displayName);
  }

  /** Delete from the editor's delete button — asks the same question as the header action. */
  protected onEditorDelete(id: string): void {
    const c = this.selected();
    this.confirmDeleteById(id, c?.id === id ? c.displayName : '');
  }

  /**
   * Asks before deleting, naming the relationships that go with the contact. The count comes from
   * the server (the relationship read), so this client asks the same question as the desktop;
   * relationships do not block the deletion, they are removed with the contact. The reasons that do
   * block it (case party, invoice recipient, payment counterparty) stay with the server.
   */
  private confirmDeleteById(id: string, name: string): void {
    this.cases.relationCount(id).subscribe((count) => {
      const question = count > 0
        ? this.transloco.translate('kontakte.relations.deleteConfirm', { name, count })
        : this.transloco.translate('kontakte.deleteConfirm', { name });
      if (confirm(question)) {
        this.onDelete(id);
      }
    });
  }

  protected onDelete(id: string): void {
    this.cases.remove(id).subscribe({
      next: () => {
        this.closeEditor();
        this.selectedId.set(null);
        this.selected.set(null);
        this.cases.reload();
      },
      error: () => undefined,
    });
  }

  /** Switches the server-side filter and reloads the first page. */
  protected setFilter(f: ContactFilter): void {
    if (this.filter() === f) {
      return;
    }
    this.filter.set(f);
    this.cases.setFilter(f);
  }

  /** Debounces keystrokes into a server-side search (250ms). */
  protected onSearch(value: string): void {
    this.search.set(value);
    if (this.searchDebounce) {
      clearTimeout(this.searchDebounce);
    }
    this.searchDebounce = setTimeout(() => this.cases.setSearch(value), 250);
  }

  /** Loads the next page when the list is scrolled near the bottom. */
  protected onScroll(event: Event): void {
    const el = event.target as HTMLElement;
    if (el.scrollHeight - el.scrollTop - el.clientHeight < 240) {
      this.cases.loadMore();
    }
  }

  protected select(id: string): void {
    const tab = this.pendingTab ?? 'overview';
    this.pendingTab = null;
    this.selectedId.set(id);
    this.activeTab.set('overview');
    this.detailLoading.set(true);
    this.selected.set(null);
    this.contactCases.set(null);
    this.casesError.set(false);
    this.contactRelations.set(null);
    this.relationsError.set(false);
    this.relationOpError.set(null);
    this.relationDialog.set(null);
    this.contactDocs.set(null);
    this.docsError.set(false);
    this.docSearch.set('');
    this.previewDoc.set(null);
    this.contactTags.set(null);
    this.tagError.set(false);
    this.reloadTags(id);
    if (tab !== 'overview') {
      this.selectTab(tab);
    }
    this.cases.loadDetail(id).subscribe((detail) => {
      // ignore a stale response if the user already picked another contact
      if (this.selectedId() === id) {
        this.selected.set(detail);
        this.detailLoading.set(false);
      }
    });
  }

  private reloadTags(id: string): void {
    this.cases.tags(id).subscribe((t) => { if (this.selectedId() === id) { this.contactTags.set(t); } });
  }

  /**
   * Persists a label change from the label editor: added labels and changed list-label values are
   * set by name (PUT /v5/contacts/{id}/tags — the server updates a list label's value in place),
   * removed labels are deleted by their tag id. Applied optimistically, then reconciled with the
   * server's labels.
   */
  protected onTagsChanged(next: LabelValue[]): void {
    const id = this.selectedId();
    const current = this.contactTags();
    if (!id || !current || this.tagBusy()) {
      return;
    }
    const before = new Map(current.map((t) => [t.name, t] as const));
    const after = new Map(next.map((l) => [l.name, l] as const));
    const ops: Observable<unknown>[] = [];
    for (const [name, l] of after) {
      const old = before.get(name);
      if (!old) {
        ops.push(this.cases.addTag(id, name, l.value || undefined));
      } else if (old.value !== l.value) {
        ops.push(this.cases.addTag(id, name, l.value));
      }
    }
    for (const [name, t] of before) {
      if (!after.has(name)) {
        ops.push(this.cases.removeTag(t.id));
      }
    }
    if (!ops.length) {
      return;
    }
    this.contactTags.set(next.map((l) => ({ id: before.get(l.name)?.id ?? 'pending', name: l.name, value: l.value })));
    this.tagBusy.set(true);
    this.tagError.set(false);
    forkJoin(ops).subscribe({
      next: () => { this.tagBusy.set(false); this.reloadTags(id); },
      error: () => { this.tagBusy.set(false); this.tagError.set(true); this.reloadTags(id); },
    });
  }

  /** Switches tabs and lazily loads the tab's data on first open. */
  protected selectTab(tab: ContactTab): void {
    this.activeTab.set(tab);
    if (tab === 'cases' && this.contactCases() === null && !this.casesLoading()) {
      this.loadCases();
    } else if (tab === 'relations' && this.contactRelations() === null && !this.relationsLoading()) {
      this.loadRelations();
    } else if (tab === 'documents' && this.contactDocs() === null && !this.docsLoading()) {
      this.loadDocuments();
    }
  }

  /** Loads the contact's relationships (GET /v8/contacts/{id}/relations). */
  protected loadRelations(): void {
    const id = this.selectedId();
    if (!id) { return; }
    this.relationsLoading.set(true);
    this.relationsError.set(false);
    this.cases.relations(id).subscribe({
      next: (rows) => { if (this.selectedId() === id) { this.contactRelations.set(rows); this.relationsLoading.set(false); } },
      error: () => { if (this.selectedId() === id) { this.relationsError.set(true); this.relationsLoading.set(false); } },
    });
  }

  /** Company/city of the other contact, where that adds something to its display name. */
  protected relationMeta(r: ContactRelation): string {
    const company = r.otherContactCompany && r.otherContactCompany !== r.otherContactName ? r.otherContactCompany : '';
    return [company, r.otherContactCity].filter(Boolean).join(' · ');
  }

  /**
   * Opens the other contact via the /contacts/:id deep link — the same navigation the list rows and
   * the pinned shortcuts use — keeping this section open, so the network can be walked (the other
   * contact lists the relationship back).
   */
  protected openRelated(r: ContactRelation): void {
    if (!r.otherContactId) { return; }
    this.pendingTab = 'relations';
    this.router.navigate(['/contacts', r.otherContactId]);
  }

  protected openAddRelation(): void {
    this.relationError.set(null);
    this.relationOpError.set(null);
    this.relationDialog.set({ relation: null });
  }

  protected openEditRelation(r: ContactRelation): void {
    this.relationError.set(null);
    this.relationOpError.set(null);
    this.relationDialog.set({ relation: r });
  }

  /**
   * Records a new relationship or writes the changed note. A label picked from the type's reverse
   * side (`labelTo`) means the other contact is the `from` side, so the two contacts are swapped
   * before the write. Rejections (already recorded, self-relation, unknown type) are shown with the
   * server's own message.
   */
  protected saveRelation(w: ContactRelationWrite): void {
    const id = this.selectedId();
    const dlg = this.relationDialog();
    if (!id || !dlg || this.relationSaving()) {
      return;
    }
    const done = () => {
      this.relationSaving.set(false);
      this.relationDialog.set(null);
      this.loadRelations();
    };
    const failed = (e: HttpErrorResponse) => {
      this.relationSaving.set(false);
      this.relationError.set(this.relationErrorMsg(e));
    };
    this.relationSaving.set(true);
    if (dlg.relation) {
      this.cases.updateRelationNote(id, dlg.relation.id, w.note).subscribe({ next: done, error: failed });
      return;
    }
    const fromId = w.reverse ? w.otherContactId : id;
    const otherId = w.reverse ? id : w.otherContactId;
    this.cases.addRelation(fromId, otherId, w.typeId, w.note).subscribe({ next: done, error: failed });
  }

  /** Removes a relationship after a confirmation, then refreshes the section. */
  protected confirmRemoveRelation(r: ContactRelation): void {
    const id = this.selectedId();
    if (!id || this.relationRemoving()) {
      return;
    }
    const name = [r.label, r.otherContactName].filter(Boolean).join(' ');
    if (!confirm(this.transloco.translate('kontakte.relations.removeConfirm', { name }))) {
      return;
    }
    this.relationOpError.set(null);
    this.relationRemoving.set(r.id);
    this.cases.removeRelation(id, r.id).subscribe({
      next: () => { this.relationRemoving.set(null); if (this.selectedId() === id) { this.loadRelations(); } },
      error: (e: HttpErrorResponse) => { this.relationRemoving.set(null); this.relationOpError.set(this.relationErrorMsg(e)); },
    });
  }

  /**
   * The server's message for a rejected relationship write, shown instead of a generic failure. The
   * v8 error envelope is {status, error, message} with the message prefixed by the exception type,
   * which is dropped for display; falls back to a generic text.
   */
  private relationErrorMsg(e: HttpErrorResponse): string {
    const body = e?.error;
    let raw = '';
    if (body && typeof body === 'object' && typeof body.message === 'string') {
      raw = body.message;
    } else if (typeof body === 'string') {
      raw = body;
    }
    const msg = raw.replace(/^\w*(?:Exception|Error):\s*/, '').trim();
    return msg || this.transloco.translate('kontakte.relations.writeError');
  }

  /** Loads the cases the contact is involved in (GET /v5/contacts/{id}/cases). */
  protected loadCases(): void {
    const id = this.selectedId();
    if (!id) { return; }
    this.casesLoading.set(true);
    this.casesError.set(false);
    this.cases.cases(id).subscribe({
      next: (rows) => { if (this.selectedId() === id) { this.contactCases.set(rows); this.casesLoading.set(false); } },
      error: () => { if (this.selectedId() === id) { this.casesError.set(true); this.casesLoading.set(false); } },
    });
  }

  /** Loads the contact's own documents (GET /v7/contacts/{id}/documents). */
  protected loadDocuments(): void {
    const id = this.selectedId();
    if (!id) { return; }
    this.docsLoading.set(true);
    this.docsError.set(false);
    this.cases.documents(id).subscribe({
      next: (docs) => { if (this.selectedId() === id) { this.contactDocs.set(docs); this.docsLoading.set(false); } },
      error: () => { if (this.selectedId() === id) { this.docsError.set(true); this.docsLoading.set(false); } },
    });
  }

  /** File-input change handler → upload the picked file(s). */
  protected onUpload(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = ''; // allow re-selecting the same file later
    void this.uploadFiles(files);
  }

  /** Drag&drop: highlight the drop zone while a drag with files is over it. */
  protected onDragOver(event: DragEvent): void {
    if (event.dataTransfer?.types.includes('Files')) {
      event.preventDefault(); // required so the drop event fires
      this.dragOver.set(true);
    }
  }

  protected onDragLeave(): void {
    this.dragOver.set(false);
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(false);
    void this.uploadFiles(Array.from(event.dataTransfer?.files ?? []));
  }

  /** Uploads the given file(s) to the current contact (base64), then refreshes the documents list. */
  private async uploadFiles(files: File[]): Promise<void> {
    const id = this.selectedId();
    if (!files.length || !id) {
      return;
    }
    this.docUploading.set(true);
    this.docUploadError.set(false);
    let failed = false;
    for (const file of files) {
      try {
        const base64 = await readAsBase64(file);
        await firstValueFrom(this.cases.uploadDocument(id, file.name, base64));
      } catch {
        failed = true;
      }
    }
    this.docUploading.set(false);
    this.docUploadError.set(failed);
    if (this.selectedId() === id) {
      this.loadDocuments();
    }
  }

  /** Confirms, then soft-deletes a contact document and refreshes the list. */
  protected confirmDeleteDoc(doc: ContactDocument): void {
    if (this.docDeleting()) {
      return;
    }
    if (!confirm(this.transloco.translate('kontakte.docs.deleteConfirm', { name: doc.name }))) {
      return;
    }
    const id = this.selectedId();
    this.docDeleting.set(doc.id);
    this.cases.deleteDocument(doc.id).subscribe({
      next: () => {
        this.docDeleting.set(null);
        if (this.selectedId() === id) {
          this.loadDocuments();
        }
      },
      error: () => { this.docDeleting.set(null); },
    });
  }

  /** The documents to show: filtered by the search term, sorted by the active criterion. */
  protected visibleDocs(): ContactDocument[] {
    const all = this.contactDocs() ?? [];
    const term = this.docSearch().trim().toLowerCase();
    const docs = term ? all.filter((d) => d.name.toLowerCase().includes(term)) : [...all];
    const { key, dir } = this.docSort();
    const mul = dir === 'asc' ? 1 : -1;
    return docs.sort((a, b) => {
      let p = 0;
      switch (key) {
        case 'name': p = a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }); break;
        case 'date': p = a.date < b.date ? -1 : a.date > b.date ? 1 : 0; break;
        case 'size': p = a.sizeBytes - b.sizeBytes; break;
      }
      p *= mul;
      return p !== 0 ? p : a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
    });
  }

  protected toggleSort(key: ContactDocSortKey): void {
    const cur = this.docSort();
    if (cur.key === key) {
      this.docSort.set({ key, dir: cur.dir === 'asc' ? 'desc' : 'asc' });
    } else {
      this.docSort.set({ key, dir: key === 'date' || key === 'size' ? 'desc' : 'asc' });
    }
  }

  protected sortArrow(key: ContactDocSortKey): string {
    const s = this.docSort();
    return s.key === key ? (s.dir === 'asc' ? ' ▲' : ' ▼') : '';
  }

  protected docKind(doc: ContactDocument): string {
    return fileKind(doc.ext);
  }

  protected docIcon(doc: ContactDocument): string {
    return fileKindIcon(doc.ext);
  }

  protected canPreview(doc: ContactDocument): boolean {
    return previewKindOf(doc.ext) !== 'none';
  }

  /** Opens the shared preview overlay (download-only kinds just download). Uses the contact source. */
  protected preview(doc: ContactDocument): void {
    if (previewKindOf(doc.ext) === 'none') {
      this.download(doc);
      return;
    }
    this.previewDoc.set({ id: doc.id, name: doc.name, ext: doc.ext, source: 'contact' });
  }

  protected download(doc: ContactDocument): void {
    this.content.download({ id: doc.id, name: doc.name, ext: doc.ext, source: 'contact' });
  }

  protected clearSelection(): void {
    this.selectedId.set(null);
    this.selected.set(null);
  }

  /** Readable foreground (black/white) for a "#rrggbb" background, by perceived luminance. */
  protected contrastOn(hex: string): string {
    const m = /^#?([0-9a-f]{6})$/i.exec(hex);
    if (!m) { return '#fff'; }
    const n = parseInt(m[1], 16);
    const r = (n >> 16) & 0xff, g = (n >> 8) & 0xff, b = n & 0xff;
    return 0.299 * r + 0.587 * g + 0.114 * b > 150 ? '#16232e' : '#fff';
  }

  protected initials(name: string): string {
    return name
      .replace(/[,]/g, ' ')
      .split(/\s+/)
      .map((w) => w.match(/[a-z0-9]/i)?.[0] ?? '')
      .filter(Boolean)
      .slice(0, 2)
      .join('')
      .toUpperCase();
  }
}

/** Reads a File as a base64 string (without the data-URL prefix), for the upload payload. */
function readAsBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const result = String(reader.result);
      const comma = result.indexOf(',');
      resolve(comma >= 0 ? result.slice(comma + 1) : result);
    };
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}
