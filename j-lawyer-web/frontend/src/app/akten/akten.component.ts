import { ChangeDetectionStrategy, Component, computed, DestroyRef, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { DocumentPreviewComponent } from '../shared/document-preview.component';
import { DocumentContentService } from '../shared/document-content.service';
import { fileKind, kindGlyph, PreviewDoc, previewKindOf } from '../shared/document-preview.models';
import { catchError, debounceTime, defer, distinctUntilChanged, filter, finalize, firstValueFrom, forkJoin, interval, map, Observable, of, Subject, switchMap, take } from 'rxjs';
import { CaseFilter, CasesService } from './cases.service';
import { PinsService } from '../shell/pins.service';
import { CaseEditorComponent } from './case-editor.component';
import { PartyAddComponent } from './party-add.component';
import { HistoryAddDialogComponent } from './history-add-dialog.component';
import { PartyEditorComponent } from './party-editor.component';
import { CustomField, CustomFieldsService } from '../settings/custom-fields.service';
import { TimesheetEditorComponent, TimesheetSaveResult } from './timesheet-editor.component';
import { TimesheetDetailComponent } from './timesheet-detail.component';
import { PositionEditorComponent, PositionEditResult, PositionMode } from './position-editor.component';
import { TimesheetQuickStartComponent } from './timesheet-quick-start.component';
import { TimesheetQuickStopComponent } from './timesheet-quick-stop.component';
import { TimesheetTrackingService } from './timesheet-tracking.service';
import { AccountEntryEditorComponent, ContactOption, InvoiceOption } from './account-entry-editor.component';
import { InvoiceEditorComponent } from './invoice-editor.component';
import { InvoicePositionsComponent } from './invoice-positions.component';
import { PaymentEditorComponent } from './payment-editor.component';
import { DocumentActionsComponent, FolderOption } from './document-actions.component';
import { OfficeEditorComponent } from './office-editor.component';
import { OFFICE_EDITABLE_EXT } from './document-actions.util';
import { OfficeConfigService } from '../settings/office-config.service';
import { DocumentBulkBarComponent } from './document-bulk-bar.component';
import { DocumentMetadataDialogComponent } from './document-metadata-dialog.component';
import { DocumentTransferDialogComponent } from './document-transfer-dialog.component';
import { PdfToolsDialogComponent } from './pdf-tools-dialog.component';
import { CaseExportDialogComponent } from './case-export-dialog.component';
import { CaseExportMenuComponent } from './case-export-menu.component';
import { ExportService } from './export.service';
import { NoteDialogComponent } from './note-dialog.component';
import { VoiceMemoDialogComponent } from './voice-memo-dialog.component';
import { isConvertible, isPdf, isTemplateFile, PdfTool, TransferMode } from './document-actions.util';
import { DocumentMessagesDialogComponent } from './document-messages-dialog.component';
import { DocumentFromTemplateComponent, DocumentFromTemplateResult } from './document-from-template.component';
import { CaseTimelineComponent } from './case-timeline.component';
import {
  formatDurationMs, positionMillis, runningElapsed as elapsedOf, sumDuration, sumInvoiceable, sumNet, toServerDateTime, serverMessage,
} from './timesheet.util';
import { EventEditorComponent } from '../calendar/event-editor.component';
import { CalendarService } from '../calendar/calendar.service';
import { CalendarEvent, CalendarEventType, CaseRef, EventDraft, LinkedDocument } from '../calendar/calendar.models';
import { LINKED_DOCS_TOOLTIP_MAX, linkedDocsTooltip } from '../calendar/linked-documents.util';
import { AuthService } from '../core/auth/auth.service';
import { ConfiguredTags, TagDefinition } from '../shared/tag-definition.models';
import { TagDefinitionService } from '../shared/tag-definition.service';
import { ProfileService } from '../settings/profile.service';
import { EmailComposeComponent } from '../communication/email-compose.component';
import { EmailService } from '../communication/email.service';
import { Mailbox } from '../communication/email.models';
import { BeaComposeComponent } from '../bea/bea-compose.component';
import { BeaService } from '../bea/bea.service';
import { ContactsService } from '../contacts/contacts.service';
import { DocumentsService } from '../documents/documents.service';
import { highlightSegments, Segment } from '../documents/search-query.util';
import { RecipientSuggestion } from '../contacts/contact.models';
import {
  AccountEntry, AccountEntryWrite, CaseDetail, CaseDocument, CaseGroup, CaseHistoryEntry, CaseInvoice, CaseLink, CaseMessage,
  CaseOverview, CasePayment, CaseTag, CaseTimesheet, CaseWrite, CORRESPONDENT_IN, CORRESPONDENT_OUT, docDisplayTitle, DocFolder, DocSortKey, DueDate, InvoicePool, InvoiceType, InvoiceWrite,
  Party, PartyRelation, PartyRelationLine, PartyUpdate, PaymentWrite, PositionWrite, TimesheetPosition, TimesheetWrite,
} from './case.models';

/** A document list row with its position in the parent/attachment hierarchy. */
interface DocRow {
  doc: CaseDocument;
  /** Indentation level (0 = top level). */
  depth: number;
  /** Number of attachments (children) in the whole case. */
  childCount: number;
  /** Whether at least one attachment is visible under the current folder/search selection. */
  hasVisibleChildren: boolean;
  expanded: boolean;
  /** Title of the parent when the document is an attachment whose parent is not visible; '' otherwise. */
  parentHint: string;
}

/** A row in the document folder tree, flattened for display with indentation + a doc count. */
interface DocFolderRow {
  id: string;
  name: string;
  depth: number;
  count: number;
  isRoot: boolean;
}

type CaseTab = 'overview' | 'documents' | 'parties' | 'deadlines' | 'finance' | 'zeiten' | 'history';
/** Sub-view within the finance tab (invoices, payments and the case account are too much for one screen). */
type FinanceView = 'invoices' | 'payments' | 'account';
/** Status filter for the Zeiten tab (show all timesheets, only open, or only closed ones). */
type ZeitenFilter = 'all' | 'open' | 'closed';
/** A timesheet with its loaded positions (the "Zeiten" tab lists positions per timesheet). */
interface TimesheetView extends CaseTimesheet {
  positions: TimesheetPosition[];
}

/** Hits of the content search within one case (as the desktop client). */
const MAX_CASE_HITS = 5000;

/**
 * Akten (cases) module — responsive master-detail (design-mockup.html): searchable case
 * list + case detail (overview with parties, deadlines, recent documents, note). Data comes
 * from the real REST API via CasesService. The list is filtered/searched and paginated
 * server-side (infinite scroll via {@link CasesService.loadMore}); the detail is fetched
 * lazily per selection.
 */
@Component({
  selector: 'jl-akten',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, FormsModule, IconComponent, DatePipe, DecimalPipe, DocumentPreviewComponent,
    CaseEditorComponent, PartyAddComponent, HistoryAddDialogComponent, PartyEditorComponent, EventEditorComponent,
    TimesheetEditorComponent, TimesheetDetailComponent, PositionEditorComponent, AccountEntryEditorComponent,
    TimesheetQuickStartComponent, TimesheetQuickStopComponent,
    InvoiceEditorComponent, InvoicePositionsComponent, PaymentEditorComponent, DocumentActionsComponent, OfficeEditorComponent,
    DocumentBulkBarComponent, CaseTimelineComponent, DocumentMetadataDialogComponent, DocumentMessagesDialogComponent,
    DocumentFromTemplateComponent, PdfToolsDialogComponent, CaseExportDialogComponent, CaseExportMenuComponent, NoteDialogComponent, VoiceMemoDialogComponent, DocumentTransferDialogComponent, EmailComposeComponent, BeaComposeComponent],
  template: `
    @if (caseExport()) { <jl-case-export-dialog (closed)="caseExport.set(false)" /> }
    <div class="master-detail" [class.show-detail]="selectedId()">
      <!-- Aktenliste -->
      <section class="list">
        <header class="list-head">
          <h1>{{ 'akten.title' | transloco }}</h1>
          <span class="count">{{ cases.total() }}</span>
          <button type="button" class="hbtn" (click)="caseExport.set(true)" [title]="'akten.export.cases.title' | transloco" [attr.aria-label]="'akten.export.cases.title' | transloco">
            <jl-icon name="download" [size]="15" />
          </button>
          <button type="button" class="btn-primary" (click)="openNewCase()" [disabled]="newCaseLoading()">
            <jl-icon name="plus" [size]="14" />{{ 'akten.new' | transloco }}
          </button>
        </header>

        <div class="filters" role="tablist">
          @for (f of filters; track f) {
            <button type="button" class="chip" [class.on]="filter() === f" (click)="setFilter(f)">
              {{ 'akten.filter.' + f | transloco }}
            </button>
          }
        </div>

        <label class="search">
          <jl-icon name="search" [size]="14" />
          <input type="search" [placeholder]="'akten.searchCases' | transloco"
                 [value]="search()" (input)="onSearch($any($event.target).value)" />
        </label>

        <div class="rows" (scroll)="onScroll($event)">
          @if (cases.listLoading() && cases.overviews().length === 0) {
            <p class="muted loading">{{ 'akten.loading' | transloco }}</p>
          } @else if (cases.listError() && cases.overviews().length === 0) {
            <p class="empty">
              {{ 'akten.error' | transloco }}
              <button type="button" class="btn-retry" (click)="cases.reload()">{{ 'akten.retry' | transloco }}</button>
            </p>
          } @else {
            @for (c of cases.overviews(); track c.id) {
              <button type="button" class="row" [class.sel]="c.id === selectedId()" (click)="open(c.id)">
                <span class="az">{{ c.fileNumber }}</span>
                <span class="name">{{ c.name }}</span>
                <span class="sub">{{ c.subjectField || c.reason || '—' }}{{ c.lawyer ? ' · ' + c.lawyer : '' }}</span>
                <span class="r-right">
                  <span class="pill" [class]="c.status">{{ 'akten.status.' + c.status | transloco }}</span>
                  <span class="date">{{ c.lastChanged | date: 'dd.MM.yy' }}</span>
                </span>
              </button>
            } @empty {
              <p class="empty">{{ 'akten.empty' | transloco }}</p>
            }
            @if (cases.listLoading() && cases.overviews().length > 0) {
              <p class="muted loading more">{{ 'akten.loadingMore' | transloco }}</p>
            }
          }
        </div>
      </section>

      <!-- Aktendetail -->
      <section class="detail">
        @if (detailLoading()) {
          <p class="muted detail-empty">{{ 'akten.loading' | transloco }}</p>
        } @else {
          @if (selected(); as c) {
          <div class="detail-head">
            <button type="button" class="back" (click)="clearSelection()">‹ {{ 'akten.back' | transloco }}</button>
            <div class="crumbs">{{ 'akten.title' | transloco }} › <b>{{ c.fileNumber }}</b></div>
            <div class="title-row">
              <h2>{{ c.name }}</h2>
              <span class="pill" [class]="c.status">{{ 'akten.status.' + c.status | transloco }}</span>
              <button type="button" class="pin-toggle" [class.on]="pins.isPinned('case', c.id)"
                      (click)="togglePin(c)"
                      [title]="(pins.isPinned('case', c.id) ? 'pins.unpinItem' : 'pins.pinItem') | transloco">
                <jl-icon name="pushpin" [size]="16" />
              </button>
              <span class="head-actions">
                <button type="button" class="hbtn" (click)="openEditCase()" [title]="'akten.editCase' | transloco">
                  <jl-icon name="edit" [size]="15" /> {{ 'akten.edit' | transloco }}
                </button>
                <jl-timesheet-quick-start [caseId]="c.id" [fileNumber]="c.fileNumber" [caseName]="c.name" [archived]="c.archived"
                                          (changed)="onQuickTracking()" (stopped)="quickStopped.set($event)" />
                <jl-case-export-menu [caseId]="c.id" [hasDocuments]="c.documents.length > 0" (pdf)="exportAsPdf(c.documents)" />
              </span>
            </div>
            <div class="meta">
              <span><span class="k">{{ 'akten.meta.fileNumber' | transloco }}</span> <b>{{ c.fileNumber }}</b></span>
              <span><span class="k">{{ 'akten.meta.subjectField' | transloco }}</span> <b>{{ c.subjectField || '—' }}</b></span>
              <span><span class="k">{{ 'akten.meta.lawyer' | transloco }}</span> <b>{{ c.lawyer || '—' }}</b></span>
              <span><span class="k">{{ 'akten.meta.claimValue' | transloco }}</span> <b>{{ c.claimValue | number: '1.2-2' }} €</b></span>
            </div>
            <jl-case-timeline [dueDates]="c.dueDates" (pick)="openEditDue($event)" />
            <div class="tabs" role="tablist">
              @for (t of tabs; track t) {
                <button type="button" class="tab" [class.on]="activeTab() === t" (click)="selectTab(t)">
                  {{ 'akten.tabs.' + t | transloco }}
                </button>
              }
            </div>
          </div>

          <div class="detail-body">
            @if (activeTab() === 'overview') {
              <div class="grid">
                <!-- Notiz (weiter oben, meist wichtig) -->
                @if (c.notice) {
                  <div class="card full">
                    <div class="card-h"><h3>{{ 'akten.note' | transloco }}</h3></div>
                    <div class="card-b"><p class="note">{{ c.notice }}</p></div>
                  </div>
                }

                <!-- Grund & Verantwortliche -->
                <div class="card">
                  <div class="card-h"><h3>{{ 'akten.about' | transloco }}</h3></div>
                  <div class="card-b">
                    <dl class="kv">
                      <dt>{{ 'akten.meta.reason' | transloco }}</dt><dd>{{ c.reason || '—' }}</dd>
                      <dt>{{ 'akten.meta.lawyer' | transloco }}</dt><dd>{{ c.lawyer || '—' }}</dd>
                      <dt>{{ 'akten.meta.assistant' | transloco }}</dt><dd>{{ c.assistant || '—' }}</dd>
                    </dl>
                  </div>
                </div>

                <!-- Eigene Felder -->
                @if (caseCustomFields().length) {
                  <div class="card">
                    <div class="card-h"><h3>{{ 'akten.editor.group.custom' | transloco }}</h3></div>
                    <div class="card-b">
                      <dl class="kv">
                        @for (cf of caseCustomFields(); track cf.key) {
                          <dt>{{ cf.label }}</dt><dd>{{ cfVal(c, cf.key) || '—' }}</dd>
                        }
                      </dl>
                    </div>
                  </div>
                }

                <!-- Etiketten -->
                <div class="card">
                  <div class="card-h"><h3>{{ 'akten.tags' | transloco }}</h3></div>
                  <div class="card-b">
                    @if (caseTags() === null) {
                      <p class="muted">{{ 'akten.loading' | transloco }}</p>
                    } @else {
                      <div class="chips">
                        @for (def of tagDefs().listTags; track def.id) {
                          <span class="chip list-chip" [style]="tagDefs().style(def.name, multiTagValue(def))">
                            <span class="lc-name">{{ def.name }}</span>
                            <select #mtSel class="lc-select" (change)="setMultiTag(def, mtSel.value)">
                              <option value="" [selected]="!multiTagValue(def)">—</option>
                              @for (v of def.values; track v.id) {
                                <option [value]="v.value" [selected]="multiTagValue(def) === v.value">{{ v.value }}</option>
                              }
                            </select>
                          </span>
                        }
                        @for (t of singleTags(); track t.id) {
                          <span class="chip removable" [style]="tagDefs().style(t.name)">{{ t.name }}
                            <button type="button" class="chip-x" (click)="removeTag(t)" [title]="'akten.tag.remove' | transloco">✕</button>
                          </span>
                        }
                        @if (!singleTags().length && !tagDefs().listTags.length) {
                          <span class="muted">{{ 'akten.noTags' | transloco }}</span>
                        }
                      </div>
                      @if (availableTags().length) {
                        <select class="add-select" #tagSel (change)="addTag(tagSel.value); tagSel.value=''">
                          <option value="">+ {{ 'akten.tag.add' | transloco }}</option>
                          @for (t of availableTags(); track t) { <option [value]="t">{{ t }}</option> }
                        </select>
                      }
                    }
                  </div>
                </div>

                <!-- Beteiligte -->
                <div class="card">
                  <div class="card-h"><h3>{{ 'akten.parties' | transloco }}</h3></div>
                  <div class="card-b">
                    @for (p of c.parties; track p.id) {
                      <div class="party">
                        <span class="pa" [style.background]="p.color || null" [style.color]="p.color ? contrastOn(p.color) : null">{{ initials(p.contact || p.involvementType) }}</span>
                        <span>
                          <span class="role">{{ p.involvementType || '—' }}</span>
                          <span class="nm">{{ p.contact || '—' }}</span>
                          @if (p.reference) { <span class="ref">{{ 'akten.party.reference' | transloco }}: {{ p.reference }}</span> }
                        </span>
                      </div>
                    } @empty {
                      <p class="muted">{{ 'akten.noParties' | transloco }}</p>
                    }
                  </div>
                </div>

                <!-- Verknüpfte Akten -->
                <div class="card">
                  <div class="card-h">
                    <h3>{{ 'akten.links.title' | transloco }}</h3>
                    @if (caseLinks()?.length) { <span class="card-count">{{ caseLinks()?.length }}</span> }
                  </div>
                  <div class="card-b">
                    @if (caseLinks() === null) {
                      <p class="muted">{{ 'akten.loading' | transloco }}</p>
                    } @else {
                      @for (l of caseLinks(); track l.id) {
                        <div class="lnk">
                          <button type="button" class="lnk-main" (click)="openLinkedCase(l)"
                                  [title]="'akten.links.open' | transloco">
                            <span class="lnk-az">{{ l.linkedCaseFileNumber }}</span>
                            <span class="lnk-nm">
                              {{ l.linkedCaseName || '—' }}
                              @if (l.linkedCaseArchived) {
                                <span class="lnk-arch">{{ 'akten.links.archived' | transloco }}</span>
                              }
                            </span>
                            @if (l.description) { <span class="lnk-desc">{{ l.description }}</span> }
                          </button>
                          <span class="row-actions">
                            <button type="button" class="row-edit" (click)="openEditLink(l)" [title]="'akten.links.edit' | transloco">
                              <jl-icon name="edit" [size]="15" />
                            </button>
                            <button type="button" class="row-edit row-del" [disabled]="linkRemoving() === l.id"
                                    (click)="confirmRemoveLink(l)" [title]="'akten.links.remove' | transloco">
                              <jl-icon name="trash" [size]="15" />
                            </button>
                          </span>
                        </div>
                      } @empty {
                        <p class="muted">{{ 'akten.links.none' | transloco }}</p>
                      }
                      <button type="button" class="add-select" (click)="openAddLink()">+ {{ 'akten.links.add' | transloco }}</button>
                    }
                  </div>
                </div>

                <!-- Berechtigungen -->
                <div class="card">
                  <div class="card-h"><h3>{{ 'akten.permissions' | transloco }}</h3></div>
                  <div class="card-b">
                    @if (caseGroups() === null) {
                      <p class="muted">{{ 'akten.loading' | transloco }}</p>
                    } @else {
                      <div class="chips">
                        @for (g of caseGroups(); track g.id) {
                          <span class="chip removable">{{ g.name }}
                            <button type="button" class="chip-x" (click)="removeAllowedGroup(g)" [title]="'akten.perm.remove' | transloco">✕</button>
                          </span>
                        } @empty {
                          <span class="muted">{{ 'akten.noPermissions' | transloco }}</span>
                        }
                      </div>
                      @if (availableGroups().length) {
                        <select class="add-select" #grpSel (change)="addAllowedGroup(grpSel.value); grpSel.value=''">
                          <option value="">+ {{ 'akten.perm.add' | transloco }}</option>
                          @for (g of availableGroups(); track g.id) { <option [value]="g.id">{{ g.name }}</option> }
                        </select>
                      }
                    }
                  </div>
                </div>

                <!-- Fristen & Wiedervorlagen (überfällig + demnächst, max. 10) -->
                <div class="card">
                  <div class="card-h"><h3>{{ 'akten.deadlines' | transloco }}</h3></div>
                  <div class="card-b">
                    @for (d of overviewDueDates(); track d.id) {
                      <div class="frist" [class.overdue]="isOverdue(d)">
                        <span class="bar" [class.deadline]="d.type === 'deadline'"></span>
                        <span class="fdate">{{ d.dueDate | date: 'dd.MM.' }}</span>
                        <span class="fx">
                          <span class="ft">
                            {{ d.reason }}
                            @if (d.documents.length) {
                              <span class="fdocs" [title]="docsTitle(d.documents, 'kalender.docs.more' | transloco: { n: d.documents.length - docsMax })"
                                    [attr.aria-label]="'kalender.docs.aria' | transloco: { n: d.documents.length }">
                                <jl-icon name="paperclip" [size]="12" />
                              </span>
                            }
                          </span>
                          <span class="fs">{{ d.assignee }} · {{ 'akten.dueType.' + d.type | transloco }}</span>
                        </span>
                      </div>
                    } @empty {
                      <p class="muted">{{ 'akten.noDeadlines' | transloco }}</p>
                    }
                  </div>
                </div>

                <!-- Instant-Nachrichten -->
                <div class="card">
                  <div class="card-h">
                    <h3>{{ 'akten.messages' | transloco }}</h3>
                    @if (caseMessages()?.length) { <span class="card-count">{{ caseMessages()?.length }}</span> }
                  </div>
                  <div class="card-b">
                    @if (caseMessages() === null) {
                      <p class="muted">{{ 'akten.loading' | transloco }}</p>
                    } @else {
                      <form class="composer" (submit)="$event.preventDefault(); sendMessage()">
                        <input type="text" [value]="messageDraft()" (input)="messageDraft.set($any($event.target).value)"
                               [placeholder]="'akten.msg.placeholder' | transloco" />
                        <button type="submit" class="send-btn" [disabled]="!messageDraft().trim()">{{ 'akten.msg.send' | transloco }}</button>
                      </form>
                      <div class="chat">
                        @for (m of chatMessages(); track m.id) {
                          <div class="bubble" [class.mine]="m.sender === currentUser()">
                            <span class="bubble-meta">{{ m.sender }} · {{ m.sent | date: 'dd.MM.yyyy HH:mm' }}</span>
                            <span class="bubble-text">{{ m.content }}</span>
                          </div>
                        } @empty {
                          <p class="muted">{{ 'akten.noMessages' | transloco }}</p>
                        }
                      </div>
                    }
                  </div>
                </div>

                <!-- Letzte Dokumente (max. 20) -->
                <div class="card full">
                  <div class="card-h"><h3>{{ 'akten.recentDocs' | transloco }}</h3></div>
                  <div class="card-b">
                    @for (doc of overviewDocuments(); track doc.id) {
                      <div class="doc">
                        <span class="ftype" [class]="'kind-' + docKind(doc)" [title]="doc.ext || ''">
                          <jl-icon [name]="kindIcon(docKind(doc))" [size]="16" />
                          <span class="ext-lbl">{{ doc.ext || '—' }}</span>
                        </span>
                        <span>
                          <span class="dn" [title]="doc.name">{{ displayTitle(doc) }}</span>
                          <span class="dmeta">{{ doc.date | date: 'dd.MM.yyyy' }}</span>
                        </span>
                        <span class="dsz">{{ doc.size }}</span>
                      </div>
                    } @empty {
                      <p class="muted">{{ 'akten.noDocs' | transloco }}</p>
                    }
                  </div>
                </div>
              </div>
            } @else if (activeTab() === 'documents') {
              <div class="docs" [class.m-folders]="docMobilePane() === 'folders'" [class.m-list]="docMobilePane() === 'list'" [class.has-preview]="docWide()">
                <!-- Folder tree (multi-select; default all selected, like the Swing client) -->
                <aside class="doc-folders">
                  <header class="col-head">
                    <h3>{{ 'akten.docs.folders' | transloco }}</h3>
                    <button type="button" class="all-toggle" (click)="toggleAllFolders()">
                      {{ (allFoldersSelected() ? 'akten.docs.selectNone' : 'akten.docs.selectAll') | transloco }}
                    </button>
                    <button type="button" class="folder-add" (click)="openNewFolder()" [title]="'akten.docs.newFolder' | transloco">
                      <jl-icon name="plus" [size]="14" />
                    </button>
                    <button type="button" class="folder-add" (click)="openApplyTemplate()" [title]="'akten.docs.applyTemplate' | transloco">
                      <jl-icon name="folder" [size]="14" />
                    </button>
                    <button type="button" class="to-list" (click)="docMobilePane.set('list')">
                      {{ 'akten.docs.show' | transloco }} ({{ visibleDocs().length }}) ›
                    </button>
                  </header>
                  <div class="col-body">
                    @if (hasNoRootFolder()) {
                      <div class="fld-empty">
                        <p>{{ 'akten.docs.noStructure' | transloco }}</p>
                        <button type="button" class="fld-empty-btn" (click)="openApplyTemplate()">
                          <jl-icon name="folder" [size]="14" /><span>{{ 'akten.docs.applyTemplate' | transloco }}</span>
                        </button>
                      </div>
                    }
                    @for (f of docFolderRows(); track f.id) {
                      <div class="fld-row">
                        <button type="button" class="fld" [class.sel]="isFolderSelected(f.id)"
                                [style.padding-left.px]="10 + f.depth * 14" (click)="toggleFolder(f.id)">
                          <span class="fld-box" [class.on]="isFolderSelected(f.id)">
                            @if (isFolderSelected(f.id)) { <jl-icon name="check" [size]="11" /> }
                          </span>
                          <jl-icon name="folder" [size]="14" />
                          <span class="fld-name">{{ f.isRoot ? ('akten.docs.root' | transloco) : f.name }}</span>
                          @if (f.count > 0) { <span class="fld-badge">{{ f.count }}</span> }
                        </button>
                        @if (!f.isRoot) {
                          <button type="button" class="fld-del" [disabled]="folderBusy() === f.id"
                                  (click)="confirmDeleteFolder(f)" [title]="'akten.docs.deleteFolder' | transloco">
                            <jl-icon name="trash" [size]="13" />
                          </button>
                        }
                      </div>
                    }
                  </div>
                </aside>

                <!-- Document list -->
                <section class="doc-list">
                  <header class="col-head doc-list-head">
                    <div class="dl-title">
                      <button type="button" class="to-folders" (click)="docMobilePane.set('folders')">‹ {{ 'akten.docs.folders' | transloco }}</button>
                      @if (visibleDocs().length) {
                        <button type="button" class="sel-all" [class.on]="allVisibleSelected()"
                                (click)="toggleSelectAllVisible()" [title]="'akten.docs.bulk.selectAll' | transloco">
                          <span class="cbx" [class.on]="allVisibleSelected()">
                            @if (allVisibleSelected()) { <jl-icon name="check" [size]="11" /> }
                          </span>
                        </button>
                      }
                      @if (singleSelectedFolder(); as sf) {
                        <h3>{{ sf.isRoot ? ('akten.docs.root' | transloco) : sf.name }}</h3>
                      } @else if (allFoldersSelected()) {
                        <h3>{{ 'akten.docs.allFolders' | transloco }}</h3>
                      } @else {
                        <h3>{{ 'akten.docs.nFolders' | transloco: { n: docFolderSel().size } }}</h3>
                      }
                      <span class="count">{{ visibleDocs().length }}</span>
                    </div>
                    <div class="dl-search">
                      <jl-icon name="search" [size]="14" />
                      <input type="search" [value]="docSearch()" [placeholder]="'akten.docs.searchPlaceholder' | transloco"
                             (input)="docSearch.set($any($event.target).value)" />
                      @if (docSearch()) { <button type="button" class="clear" (click)="clearDocSearch()" aria-label="clear">✕</button> }
                      <button type="button" class="ft-toggle" [class.on]="docFulltext()" [attr.aria-pressed]="docFulltext()" (click)="toggleDocFulltext()"
                              [title]="'akten.docs.fulltextHint' | transloco">{{ 'akten.docs.fulltext' | transloco }}</button>
                    </div>
                    <div class="dl-tools">
                      <span class="sort-label">{{ 'akten.docs.sortBy' | transloco }}</span>
                      @for (s of sortKeys; track s) {
                        <button type="button" class="sort-btn" [class.on]="cases.docSort().key === s" (click)="toggleSort(s)">
                          {{ 'akten.docs.sort.' + s | transloco }}{{ sortArrow(s) }}
                        </button>
                      }
                      <button type="button" class="date-toggle" (click)="toggleDateMode()" [title]="'akten.docs.dateModeHint' | transloco">
                        {{ (cases.docDateMode() === 'change' ? 'akten.docs.dateChange' : 'akten.docs.dateCreation') | transloco }}
                      </button>
                    </div>
                  </header>
                  <div class="col-body">
                    @if (docHitsState() === 'loading') { <p class="muted ft-note">{{ 'akten.docs.fulltextSearching' | transloco }}</p> }
                    @else if (docHitsState() === 'error') { <p class="ft-note err" role="alert">{{ 'akten.docs.fulltextError' | transloco }}</p> }
                    <div class="up-row">
                      <div class="dropzone" [class.over]="dragOver()" [class.busy]="docUploading()"
                           (dragover)="onDragOver($event)" (dragleave)="onDragLeave()" (drop)="onDrop($event)"
                           (click)="fileInput.click()">
                        <jl-icon name="download" [size]="18" />
                        <span>{{ (docUploading() ? 'akten.docs.uploading' : uploadHint()) | transloco: { folder: uploadTargetName() } }}</span>
                      </div>
                      <button type="button" class="tpl-btn" (click)="templateDocDialog.set(true)" [title]="'akten.fromTemplate.title' | transloco">
                        <jl-icon name="file-text" [size]="16" /><span>{{ 'akten.fromTemplate.action' | transloco }}</span>
                      </button>
                    </div>
                    <div class="up-row">
                      <button type="button" class="tpl-btn" (click)="noteDialog.set(true)"><jl-icon name="edit" [size]="16" /><span>{{ 'akten.newNote.action' | transloco }}</span></button>
                      <button type="button" class="tpl-btn" (click)="voiceMemo.set({ doc: null })"><jl-icon name="mic" [size]="16" /><span>{{ 'akten.voiceMemo.action' | transloco }}</span></button>
                    </div>
                    <input #fileInput type="file" multiple hidden (change)="onUpload($event)" />
                    <input #cameraInput type="file" accept="image/*" capture="environment" hidden (change)="onUpload($event)" />
                    <button type="button" class="cam-btn" [disabled]="docUploading()" (click)="cameraInput.click()">
                      <jl-icon name="camera" [size]="16" /> {{ 'akten.docs.capturePhoto' | transloco }}
                    </button>
                    @if (docUploadError()) { <p class="up-error">{{ 'akten.docs.uploadError' | transloco }}</p> }
                    @if (sendError()) { <p class="up-error">{{ sendError() }}</p> }
                    @if (sendPreparing()) { <p class="muted">{{ 'akten.docs.bulk.sendPreparing' | transloco }}</p> }
                    @if (selectedDocs().length) {
                      <jl-document-bulk-bar [docs]="selectedDocs()" [caseId]="selectedId() ?? ''" [folders]="docFolderOptions()"
                                            (changed)="onBulkChanged()" (clear)="clearDocSel()" (download)="downloadDocs(selectedDocs(), $event)" [downloading]="downloading()"
                                            (properties)="openDocProperties(selectedDocs())"
                                            (sendEmail)="startSend('email')" (sendBea)="startSend('bea')"
                                            (transfer)="openTransfer(selectedDocs(), $event)" (pdfTool)="openPdfTool(selectedDocs(), $event)" />
                    }
                    @for (row of docRows(); track row.doc.id) {
                      @let doc = row.doc;
                      <div class="doc doc-row" [class.previewable]="canPreview(doc)" [class.sel]="isDocSelected(doc.id)" [class.child]="row.depth > 0" [class.marked]="markedDocId() === doc.id" [attr.data-doc]="doc.id"
                           [style.padding-left.px]="row.depth ? 14 + row.depth * 28 : null"
                           (click)="canPreview(doc) ? preview(doc) : download(doc)">
                        <button type="button" class="doc-cbx" [class.on]="isDocSelected(doc.id)"
                                (click)="toggleDocSel(doc.id, $event)" [attr.aria-label]="'akten.docs.bulk.select' | transloco">
                          @if (isDocSelected(doc.id)) { <jl-icon name="check" [size]="12" /> }
                        </button>
                        <span class="hl-stripe" [class.single]="!(doc.highlight1 && doc.highlight2)">
                          @if (doc.highlight1) { <span [style.background]="doc.highlight1"></span> }
                          @if (doc.highlight2) { <span [style.background]="doc.highlight2"></span> }
                        </span>
                        <span class="ftype" [class]="'kind-' + docKind(doc)" [title]="doc.ext || ''">
                          <jl-icon [name]="kindIcon(docKind(doc))" [size]="16" />
                          <span class="ext-lbl">{{ doc.ext || '—' }}</span>
                        </span>
                        <span class="doc-main">
                          <span class="dn">
                            @if (row.childCount > 0) {
                              <button type="button" class="kids" [class.open]="row.expanded" [disabled]="!row.hasVisibleChildren"
                                      (click)="toggleDocExpanded(doc.id, $event)"
                                      [title]="'akten.docs.meta.attachments' | transloco: { n: row.childCount }">
                                <jl-icon [name]="row.expanded ? 'chevron-down' : 'chevron-right'" [size]="12" />
                                <jl-icon name="paperclip" [size]="12" />{{ row.childCount }}
                              </button>
                            }
                            @if (doc.favorite) { <jl-icon class="fav" name="star" [size]="13" /> }
                            <span class="dn-name" [title]="doc.name">{{ displayTitle(doc) }}</span>
                            @if (doc.messageCount > 0) {
                              <button type="button" class="msgs" (click)="openDocMessages(doc, $event)"
                                      [title]="'akten.docs.msgs.count' | transloco: { n: doc.messageCount }">
                                <jl-icon name="message" [size]="12" />{{ doc.messageCount }}
                              </button>
                            }
                          </span>
                          @if (doc.correspondentName || doc.receivedDate || row.parentHint) {
                            <span class="dmeta dmeta-corr">
                              @if (doc.correspondentName) {
                                <span class="dcorr" [title]="corrTitle(doc)">{{ corrArrow(doc) }} {{ doc.correspondentName }}</span>
                              }
                              @if (doc.receivedDate) {
                                @if (doc.correspondentName) { · }{{ 'akten.docs.meta.receivedShort' | transloco }} {{ doc.receivedDate | date: 'dd.MM.yyyy' }}
                              }
                              @if (row.parentHint) {
                                @if (doc.correspondentName || doc.receivedDate) { · }<span class="dparent">{{ 'akten.docs.meta.attachmentOf' | transloco: { name: row.parentHint } }}</span>
                              }
                            </span>
                          }
                          <span class="dmeta">
                            @if (doc.title) { <span class="dfile">{{ doc.name }}</span> · }{{ (cases.docDateMode() === 'change' ? doc.changeDate : doc.date) | date: 'dd.MM.yyyy' }} · {{ doc.size }}@if (doc.version > 1) { · v{{ doc.version }} }@if (showFolderColumn() && docFolderLabel(doc)) { · <span class="dfolder"><jl-icon name="folder" [size]="11" /> {{ docFolderLabel(doc) }}</span> }
                          </span>
                          @if (docSnippet(doc); as snippet) {
                            <span class="dsnip">@for (seg of snippet; track $index) { @if (seg.mark) { <mark>{{ seg.text }}</mark> } @else { {{ seg.text }} } }</span>
                          }
                          @if (doc.tags.length || doc.keywords.length) {
                            <span class="dtags">
                              @for (t of docTags(doc); track t.name) { <span class="dtag" [style]="docTagDefs().style(t.name, t.value)">{{ t.value ? t.name + ': ' + t.value : t.name }}</span> }
                              @for (k of doc.keywords; track k) { <span class="dkw">{{ k }}</span> }
                            </span>
                          }
                        </span>
                        <span class="doc-actions">
                          @if (canPreview(doc)) {
                            <button type="button" class="doc-ibtn" (click)="$event.stopPropagation(); preview(doc)" [title]="'akten.docPreview' | transloco" [attr.aria-label]="'akten.docPreview' | transloco">
                              <jl-icon name="eye" [size]="16" />
                            </button>
                          }
                          @if (canEditInBrowser(doc)) {
                            <button type="button" class="doc-ibtn" (click)="$event.stopPropagation(); openOfficeEditor(doc)" [title]="'akten.docs.editInBrowser' | transloco" [attr.aria-label]="'akten.docs.editInBrowser' | transloco">
                              <jl-icon name="edit" [size]="16" />
                            </button>
                          }
                          <button type="button" class="doc-ibtn" (click)="$event.stopPropagation(); download(doc)" [title]="'akten.docDownload' | transloco" [attr.aria-label]="'akten.docDownload' | transloco">
                            <jl-icon name="download" [size]="16" />
                          </button>
                          <jl-document-actions (click)="$event.stopPropagation()" [doc]="doc" [caseId]="selectedId() ?? ''"
                                               [folders]="docFolderOptions()" (changed)="reloadDetail()"
                                               (preview)="preview(doc)" (download)="download(doc)" (downloadPdf)="downloadDocs([doc], true)" (editAudio)="voiceMemo.set({ doc })" (remove)="confirmDeleteDoc(doc)"
                                               (properties)="openDocProperties([doc])" (messages)="openDocMessages(doc)"
                                               (transfer)="openTransfer([doc], $event)" (pdfTool)="openPdfTool([doc], $event)" />
                        </span>
                      </div>
                    } @empty {
                      <p class="muted pad">{{ (docSearch() ? 'akten.docs.noResults' : 'akten.noDocs') | transloco }}</p>
                    }
                  </div>
                </section>
                @if (transferDialog(); as td) {
                  <jl-document-transfer-dialog [docs]="td.docs" [mode]="td.mode" [caseId]="c.id"
                                               (changed)="onDocsTransferred()" (closed)="transferDialog.set(null)" />
                }
                @if (pdfDialog(); as pd) {
                  <jl-pdf-tools-dialog [docs]="pd.docs" [tool]="pd.tool" [caseId]="c.id" [parties]="c.parties" [caseTitle]="c.fileNumber + ' ' + c.name"
                                       (changed)="onPdfToolDone()" (closed)="pdfDialog.set(null)" />
                }
                @if (metaDialogDocs(); as md) {
                  <jl-document-metadata-dialog [docs]="md" [allDocs]="c.documents" [caseId]="c.id" [parties]="c.parties"
                                               (saved)="onDocPropertiesSaved()" (closed)="metaDialogDocs.set(null)" />
                }
                @if (templateDocDialog()) {
                  <jl-document-from-template [caseId]="c.id" [folders]="docFolderOptions()" [initialFolderId]="uploadTargetFolderId()"
                                             [existingNames]="docNameList()" [parties]="c.parties"
                                             (created)="onDocFromTemplate($event)" (closed)="templateDocDialog.set(false)" />
                }
                @if (noteDialog()) {
                  <jl-note-dialog [caseId]="c.id" [caseTitle]="c.fileNumber + ' ' + c.name" [folders]="docFolderOptions()" [initialFolderId]="uploadTargetFolderId()"
                                  [existingNames]="docNameList()" (created)="onNoteCreated($event.followUp)" (closed)="noteDialog.set(false)" />
                }
                @if (voiceMemo(); as vm) {
                  <jl-voice-memo-dialog [caseId]="c.id" [doc]="vm.doc" [folders]="docFolderOptions()" [initialFolderId]="uploadTargetFolderId()"
                                        [existingNames]="docNameList()" (saved)="onVoiceMemoSaved()" (closed)="voiceMemo.set(null)" />
                }
                @if (msgDialogDoc(); as mdoc) {
                  <jl-document-messages-dialog [doc]="mdoc" [caseId]="c.id" (sent)="reloadDetail()" (closed)="msgDialogDoc.set(null)" />
                }
                @if (docWide()) {
                  <aside class="doc-preview">
                    @if (previewDoc()) {
                      <jl-document-preview [doc]="previewDoc()" [embedded]="true" (closed)="previewDoc.set(null)" (documentAdded)="reloadDetail()" />
                    } @else {
                      <div class="doc-preview-empty">{{ 'akten.docs.previewHint' | transloco }}</div>
                    }
                  </aside>
                }
              </div>
            } @else if (activeTab() === 'parties') {
              <div class="card full">
                <div class="card-h">
                  <h3>{{ 'akten.parties' | transloco }}</h3>
                  <span class="card-count">{{ c.parties.length }}</span>
                  <span class="ch-actions">
                    <button type="button" class="add-btn" (click)="partyAdding.set(true)">
                      <jl-icon name="plus" [size]="14" /> {{ 'akten.party.add' | transloco }}
                    </button>
                  </span>
                </div>
                <div class="card-b">
                  @for (p of c.parties; track p.id) {
                    <div class="party" [id]="'party-' + p.id" [class.party-flash]="!!p.addressId && flashParty() === p.addressId">
                      <span class="pa" [style.background]="p.color || null" [style.color]="p.color ? contrastOn(p.color) : null">{{ initials(p.contact || p.involvementType) }}</span>
                      <span class="party-x">
                        <span class="role">{{ p.involvementType || '—' }}</span>
                        <span class="nm">{{ p.contact || '—' }}</span>
                        @for (r of partyRelationLines().get(p.addressId) ?? []; track $index) {
                          <button type="button" class="party-rel" [style.color]="r.color || null" (click)="jumpToParty(r.otherAddressId)"
                                  [title]="r.note ? ('akten.party.relationNote' | transloco: { note: r.note }) : ('akten.party.relationJump' | transloco)">
                            <jl-icon name="link" [size]="13" />
                            <span>{{ r.label }}: {{ r.otherName }}@if (r.otherRoles) { ({{ r.otherRoles }})}</span>
                          </button>
                        }
                        @if (p.contactPerson) { <span class="ref">{{ 'akten.party.contactPerson' | transloco }}: {{ p.contactPerson }}</span> }
                        @if (p.reference) { <span class="ref">{{ 'akten.party.reference' | transloco }}: {{ p.reference }}</span> }
                        @for (cf of partyCustomFields(); track cf.key) {
                          @if (cfVal(p, cf.key)) { <span class="ref">{{ cf.label }}: {{ cfVal(p, cf.key) }}</span> }
                        }
                      </span>
                      <span class="row-actions">
                        @if (p.addressId) {
                          <button type="button" class="row-edit" (click)="openContact(p.addressId)" [title]="'akten.party.toContact' | transloco">
                            <jl-icon name="contacts" [size]="15" />
                          </button>
                        }
                        <button type="button" class="row-edit" (click)="editingParty.set(p)" [title]="'akten.party.edit' | transloco">
                          <jl-icon name="edit" [size]="15" />
                        </button>
                        <button type="button" class="row-del" [disabled]="partyRemoving() === p.id"
                                (click)="confirmRemoveParty(p)" [title]="'akten.party.remove' | transloco">
                          <jl-icon name="trash" [size]="15" />
                        </button>
                      </span>
                    </div>
                  } @empty {
                    <p class="muted">{{ 'akten.noParties' | transloco }}</p>
                  }
                </div>
              </div>
            } @else if (activeTab() === 'deadlines') {
              <div class="card full">
                <div class="card-h">
                  <h3>{{ 'akten.deadlines' | transloco }}</h3>
                  <span class="card-count">{{ c.dueDates.length }}</span>
                  <span class="ch-actions">
                    <button type="button" class="add-btn" (click)="openNewEvent()">
                      <jl-icon name="plus" [size]="14" /> {{ 'akten.due.add' | transloco }}
                    </button>
                  </span>
                </div>
                <div class="card-b">
                  @for (d of c.dueDates; track d.id) {
                    <div class="frist" [class.done]="d.done">
                      <span class="bar" [class.deadline]="d.type === 'deadline'"
                            [style.background]="d.calendarColor || null"></span>
                      <span class="fdate">{{ d.dueDate | date: 'dd.MM.yyyy' }}</span>
                      <span class="fx">
                        <span class="ft">
                          {{ d.reason }}
                          @if (d.documents.length) {
                            <span class="fdocs" [title]="docsTitle(d.documents, 'kalender.docs.more' | transloco: { n: d.documents.length - docsMax })"
                                  [attr.aria-label]="'kalender.docs.aria' | transloco: { n: d.documents.length }">
                              <jl-icon name="paperclip" [size]="12" />
                            </span>
                          }
                        </span>
                        <span class="fs">{{ d.assignee }} · {{ 'akten.dueType.' + d.type | transloco }}</span>
                      </span>
                      @if (d.done) { <jl-icon name="check" [size]="14" /> }
                      <span class="row-actions">
                        <button type="button" class="row-edit" (click)="openEditDue(d)" [title]="'akten.due.edit' | transloco">
                          <jl-icon name="edit" [size]="15" />
                        </button>
                        <button type="button" class="row-del" [disabled]="dueDeleting() === d.id"
                                (click)="confirmDeleteDue(d)" [title]="'akten.due.delete' | transloco">
                          <jl-icon name="trash" [size]="15" />
                        </button>
                      </span>
                    </div>
                  } @empty {
                    <p class="muted">{{ 'akten.noDeadlines' | transloco }}</p>
                  }
                </div>
              </div>
            } @else if (activeTab() === 'finance') {
              @if (financeLoading()) {
                <p class="muted tab-todo">{{ 'akten.loading' | transloco }}</p>
              } @else if (financeError()) {
                <p class="tab-todo">
                  {{ 'akten.error' | transloco }}
                  <button type="button" class="btn-retry" (click)="retryTab()">{{ 'akten.retry' | transloco }}</button>
                </p>
              } @else {
                <div class="grid">
                  <div class="card full finance-summary">
                    <div class="fin-kpi">
                      <span class="fk-label">{{ 'akten.finance.claimValue' | transloco }}</span>
                      <span class="fk-value">{{ c.claimValue | number: '1.2-2' }} €</span>
                    </div>
                    <div class="fin-kpi">
                      <span class="fk-label">{{ 'akten.finance.invoiced' | transloco }}</span>
                      <span class="fk-value">{{ sumGross(invoices()) | number: '1.2-2' }} €</span>
                    </div>
                    <div class="fin-kpi">
                      <span class="fk-label">{{ 'akten.finance.paid' | transloco }}</span>
                      <span class="fk-value">{{ sumPayments(payments()) | number: '1.2-2' }} €</span>
                    </div>
                  </div>

                  <div class="fin-nav" role="tablist">
                    @for (v of financeViews; track v) {
                      <button type="button" class="fin-nav-btn" [class.on]="financeView() === v" (click)="financeView.set(v)">
                        {{ 'akten.finance.view.' + v | transloco }}
                        <span class="fin-nav-count">{{ financeCount(v) }}</span>
                      </button>
                    }
                  </div>

                  @switch (financeView()) {
                    @case ('invoices') {
                      <div class="acct-bar">
                        <span class="spacer"></span>
                        <button type="button" class="add-btn" (click)="openNewInvoice()">
                          <jl-icon name="plus" [size]="14" /> {{ 'akten.inv.add' | transloco }}
                        </button>
                      </div>
                      <div class="card full">
                        <div class="card-b">
                          @for (inv of invoices(); track inv.id) {
                            <div class="fin-row inv-row">
                              <span class="fin-main">
                                <span class="dn">
                                  {{ inv.invoiceNumber || inv.name || '—' }}
                                  <span class="inv-status" [class.paid]="inv.status === 'bezahlt'" [class.draft]="inv.status === 'Entwurf'">{{ inv.status }}</span>
                                </span>
                                <span class="dmeta">
                                  {{ inv.name }}{{ inv.invoiceType ? ' · ' + inv.invoiceType : '' }}
                                  @if (inv.dueDate) { · {{ 'akten.finance.due' | transloco }} {{ inv.dueDate | date: 'dd.MM.yyyy' }} }
                                </span>
                              </span>
                              <span class="fin-amount">{{ inv.totalGross | number: '1.2-2' }} {{ inv.currency }}</span>
                              <span class="row-actions">
                                <button type="button" class="row-edit" (click)="openEditInvoice(inv)" [title]="'akten.inv.edit' | transloco">
                                  <jl-icon name="edit" [size]="15" />
                                </button>
                                <button type="button" class="row-edit" (click)="openInvoicePositions(inv)" [title]="'akten.inv.positions' | transloco">
                                  <jl-icon name="sheet" [size]="15" />
                                </button>
                                <button type="button" class="row-edit" (click)="duplicateInvoiceEntry(inv)" [title]="'akten.inv.duplicate' | transloco">
                                  <jl-icon name="plus" [size]="15" />
                                </button>
                                @if (inv.status !== 'bezahlt') {
                                  <button type="button" class="row-edit paid" [disabled]="invoiceBusy() === inv.id"
                                          (click)="markInvoicePaid(inv)" [title]="'akten.inv.markPaid' | transloco">
                                    <jl-icon name="check" [size]="15" />
                                  </button>
                                }
                                <button type="button" class="row-del" [disabled]="invoiceBusy() === inv.id"
                                        (click)="confirmDeleteInvoice(inv)" [title]="'akten.inv.delete' | transloco">
                                  <jl-icon name="trash" [size]="15" />
                                </button>
                              </span>
                            </div>
                          } @empty {
                            <p class="muted">{{ 'akten.finance.noInvoices' | transloco }}</p>
                          }
                        </div>
                      </div>
                    }
                    @case ('payments') {
                      <div class="acct-bar">
                        <span class="spacer"></span>
                        <button type="button" class="add-btn" (click)="openNewPayment()">
                          <jl-icon name="plus" [size]="14" /> {{ 'akten.pay.add' | transloco }}
                        </button>
                      </div>
                      <div class="card full">
                        <div class="card-b">
                          @for (pay of payments(); track pay.id) {
                            <div class="fin-row inv-row">
                              <span class="fin-main">
                                <span class="dn">
                                  {{ pay.paymentNumber || pay.name || '—' }}
                                  <span class="inv-status" [class.paid]="pay.status === 'ausgeführt'" [class.draft]="pay.status === 'Entwurf'">{{ pay.status }}</span>
                                </span>
                                <span class="dmeta">
                                  {{ pay.name || pay.reason }}
                                  @if (pay.targetDate) { · {{ 'akten.finance.due' | transloco }} {{ pay.targetDate | date: 'dd.MM.yyyy' }} }
                                </span>
                              </span>
                              <span class="fin-amount">{{ pay.total | number: '1.2-2' }} {{ pay.currency }}</span>
                              <span class="row-actions">
                                <button type="button" class="row-edit" (click)="openEditPayment(pay)" [title]="'akten.pay.edit' | transloco">
                                  <jl-icon name="edit" [size]="15" />
                                </button>
                                <button type="button" class="row-del" [disabled]="paymentBusy() === pay.id"
                                        (click)="confirmDeletePayment(pay)" [title]="'akten.pay.delete' | transloco">
                                  <jl-icon name="trash" [size]="15" />
                                </button>
                              </span>
                            </div>
                          } @empty {
                            <p class="muted">{{ 'akten.finance.noPayments' | transloco }}</p>
                          }
                        </div>
                      </div>
                    }
                    @case ('account') {
                      <div class="acct-bar">
                        <span class="spacer"></span>
                        <button type="button" class="add-btn" (click)="openNewAccountEntry()">
                          <jl-icon name="plus" [size]="14" /> {{ 'akten.acct.add' | transloco }}
                        </button>
                      </div>
                      @if (accountEntries()?.length) {
                        @let sum = accountSummary();
                        <!-- Kategorie-Salden (Einnahmen/Ausgaben, Fremdgeld, Auslagen), analog ArchiveFilePanel -->
                        <div class="acct-sums">
                          @for (g of sum; track g.key) {
                            <div class="acct-sum">
                              <span class="acct-sum-title">{{ 'akten.finance.acct.cat.' + g.key | transloco }}</span>
                              <div class="acct-sum-row">
                                <span>{{ 'akten.finance.acct.in' | transloco }}</span>
                                <span class="num">{{ g.in | number: '1.2-2' }} €</span>
                              </div>
                              <div class="acct-sum-row">
                                <span>{{ 'akten.finance.acct.out' | transloco }}</span>
                                <span class="num">{{ g.out | number: '1.2-2' }} €</span>
                              </div>
                              <div class="acct-sum-row net">
                                <span>{{ 'akten.finance.acct.balance' | transloco }}</span>
                                <span class="num" [class.neg]="g.net < 0">{{ g.net | number: '1.2-2' }} €</span>
                              </div>
                            </div>
                          }
                        </div>

                        <div class="card full">
                          <div class="card-b">
                            <div class="acct-scroll">
                              <table class="acct-table">
                                <thead>
                                  <tr>
                                    <th class="c-date">{{ 'akten.finance.acct.date' | transloco }}</th>
                                    <th class="c-contact">{{ 'akten.finance.acct.contact' | transloco }}</th>
                                    <th class="c-desc">{{ 'akten.finance.acct.description' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.earnings' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.spendings' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.escrowIn' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.escrowOut' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.expendituresIn' | transloco }}</th>
                                    <th class="num">{{ 'akten.finance.acct.expendituresOut' | transloco }}</th>
                                    <th class="c-act"></th>
                                  </tr>
                                </thead>
                                <tbody>
                                  @for (e of accountEntries(); track e.id) {
                                    <tr class="acct-row" (dblclick)="openEditAccountEntry(e)">
                                      <td class="c-date">{{ e.date | date: 'dd.MM.yyyy' }}</td>
                                      <td class="c-contact">{{ e.contact || '—' }}</td>
                                      <td class="c-desc">{{ e.description || '—' }}</td>
                                      <td class="num">{{ e.earnings ? (e.earnings | number: '1.2-2') : '—' }}</td>
                                      <td class="num">{{ e.spendings ? (e.spendings | number: '1.2-2') : '—' }}</td>
                                      <td class="num">{{ e.escrowIn ? (e.escrowIn | number: '1.2-2') : '—' }}</td>
                                      <td class="num">{{ e.escrowOut ? (e.escrowOut | number: '1.2-2') : '—' }}</td>
                                      <td class="num">{{ e.expendituresIn ? (e.expendituresIn | number: '1.2-2') : '—' }}</td>
                                      <td class="num">{{ e.expendituresOut ? (e.expendituresOut | number: '1.2-2') : '—' }}</td>
                                      <td class="c-act">
                                        <span class="row-actions">
                                          <button type="button" class="row-edit" (click)="openEditAccountEntry(e)" [title]="'akten.acct.edit' | transloco">
                                            <jl-icon name="edit" [size]="15" />
                                          </button>
                                          <button type="button" class="row-edit" (click)="duplicateAccountEntry(e)" [title]="'akten.acct.duplicate' | transloco">
                                            <jl-icon name="plus" [size]="15" />
                                          </button>
                                          <button type="button" class="row-del" [disabled]="accountDeleting() === e.id"
                                                  (click)="confirmDeleteAccountEntry(e)" [title]="'akten.acct.delete' | transloco">
                                            <jl-icon name="trash" [size]="15" />
                                          </button>
                                        </span>
                                      </td>
                                    </tr>
                                  }
                                </tbody>
                                <tfoot>
                                  <tr>
                                    <td class="c-date"></td>
                                    <td class="c-contact"></td>
                                    <td class="c-desc">{{ 'akten.finance.acct.totals' | transloco }}</td>
                                    <td class="num">{{ sum[0].in | number: '1.2-2' }}</td>
                                    <td class="num">{{ sum[0].out | number: '1.2-2' }}</td>
                                    <td class="num">{{ sum[1].in | number: '1.2-2' }}</td>
                                    <td class="num">{{ sum[1].out | number: '1.2-2' }}</td>
                                    <td class="num">{{ sum[2].in | number: '1.2-2' }}</td>
                                    <td class="num">{{ sum[2].out | number: '1.2-2' }}</td>
                                    <td class="c-act"></td>
                                  </tr>
                                </tfoot>
                              </table>
                            </div>
                          </div>
                        </div>
                      } @else {
                        <div class="card full"><div class="card-b">
                          <p class="muted">{{ 'akten.finance.noAccountEntries' | transloco }}</p>
                        </div></div>
                      }
                    }
                  }
                </div>
              }
            } @else if (activeTab() === 'zeiten') {
              @if (timesheetsLoading()) {
                <p class="muted tab-todo">{{ 'akten.loading' | transloco }}</p>
              } @else if (timesheetsError()) {
                <p class="tab-todo">
                  {{ 'akten.error' | transloco }}
                  <button type="button" class="btn-retry" (click)="retryTab()">{{ 'akten.retry' | transloco }}</button>
                </p>
              } @else {
                <div class="grid">
                  <div class="zeiten-bar">
                    @if (timesheets()?.length) {
                      <div class="fin-nav" role="tablist">
                        @for (f of zeitenFilters; track f) {
                          <button type="button" class="fin-nav-btn" [class.on]="zeitenFilter() === f" (click)="zeitenFilter.set(f)">
                            {{ 'akten.zeiten.filter.' + f | transloco }}
                            <span class="fin-nav-count">{{ zeitenCount(f) }}</span>
                          </button>
                        }
                      </div>
                    }
                    <span class="spacer"></span>
                    <button type="button" class="add-btn" (click)="openNewTimesheet()">
                      <jl-icon name="plus" [size]="14" /> {{ 'akten.zeiten.newProject' | transloco }}
                    </button>
                  </div>
                  @for (ts of visibleTimesheets(); track ts.id) {
                    <div class="card full">
                      <div class="card-h">
                        <h3>{{ ts.name || '—' }}</h3>
                        <span class="ts-status" [class.closed]="ts.status === 20">
                          {{ (ts.status === 20 ? 'akten.zeiten.closed' : 'akten.zeiten.open') | transloco }}
                        </span>
                        <span class="card-count">{{ ts.positions.length }}</span>
                        <span class="ch-actions">
                          <button type="button" class="row-edit" (click)="openEditTimesheet(ts)" [title]="'akten.zeiten.editProject' | transloco">
                            <jl-icon name="edit" [size]="15" />
                          </button>
                          <button type="button" class="row-del" [disabled]="timesheetDeleting() === ts.id"
                                  (click)="confirmDeleteTimesheet(ts)" [title]="'akten.zeiten.deleteProject' | transloco">
                            <jl-icon name="trash" [size]="15" />
                          </button>
                        </span>
                      </div>
                      <div class="card-b">
                        @if (ts.status !== 20) {
                          <div class="ts-tools">
                            <button type="button" class="add-btn" (click)="openStartPosition(ts)">
                              <jl-icon name="clock" [size]="14" /> {{ 'akten.zeiten.startTimer' | transloco }}
                            </button>
                            <button type="button" class="add-btn ghost" (click)="openManualPosition(ts)">
                              <jl-icon name="plus" [size]="14" /> {{ 'akten.zeiten.addManual' | transloco }}
                            </button>
                          </div>
                        }
                        @if (ts.description) { <p class="ts-desc">{{ ts.description }}</p> }
                        <div class="ts-kpis">
                          <div class="fin-kpi">
                            <span class="fk-label">{{ 'akten.zeiten.duration' | transloco }}</span>
                            <span class="fk-value">{{ tsDuration(ts.positions) }} h</span>
                          </div>
                          <div class="fin-kpi">
                            <span class="fk-label">{{ 'akten.zeiten.net' | transloco }}</span>
                            <span class="fk-value">{{ tsNet(ts.positions) | number: '1.2-2' }} €</span>
                          </div>
                          <div class="fin-kpi">
                            <span class="fk-label">{{ 'akten.zeiten.invoiceable' | transloco }}</span>
                            <span class="fk-value">{{ tsInvoiceable(ts.positions) | number: '1.2-2' }} €</span>
                          </div>
                          @if (ts.limited) {
                            <div class="fin-kpi">
                              <span class="fk-label">{{ 'akten.zeiten.limit' | transloco }}</span>
                              <span class="fk-value">{{ ts.limit | number: '1.2-2' }} € · {{ ts.percentageDone | number: '1.0-0' }} %</span>
                            </div>
                          }
                        </div>

                        <!-- Running timers are shown directly in the tab; the full list lives in the detail dialog. -->
                        @if (runningPositions(ts.positions).length) {
                          <div class="ts-running">
                            @for (p of runningPositions(ts.positions); track p.id) {
                              <div class="run-row">
                                <span class="run-pulse"></span>
                                <span class="run-main">
                                  <span class="run-title">{{ p.name || p.description || '—' }}</span>
                                  <span class="run-sub">{{ p.principal || '—' }} · {{ 'akten.zeiten.since' | transloco }} {{ p.started | date: 'dd.MM. HH:mm' }}</span>
                                </span>
                                <span class="run-time">{{ runningElapsed(p) }}</span>
                                <button type="button" class="row-edit stop" [disabled]="positionBusy() === p.id"
                                        (click)="stopRunning(ts, p)" [title]="'akten.zeiten.stopTimer' | transloco">
                                  <jl-icon name="stop" [size]="15" />
                                </button>
                              </div>
                            }
                          </div>
                        }
                        <button type="button" class="ts-detail-btn" (click)="openDetail(ts)">
                          <jl-icon name="sheet" [size]="14" />
                          {{ 'akten.zeiten.showAll' | transloco: { n: ts.positions.length } }}
                        </button>
                      </div>
                    </div>
                  } @empty {
                    <div class="card full"><div class="card-b">
                      <p class="muted">{{ 'akten.zeiten.noTimesheets' | transloco }}</p>
                    </div></div>
                  }
                </div>
              }
            } @else if (activeTab() === 'history') {
              <div class="card full">
                <div class="card-h">
                  <h3>{{ 'akten.tabs.history' | transloco }}</h3>
                  @if (history()) { <span class="card-count">{{ history()?.length ?? 0 }}</span> }
                  @if (!c.archived) {
                    <span class="ch-actions">
                      <button type="button" class="add-btn" (click)="historyAdding.set(true)">
                        <jl-icon name="plus" [size]="14" /> {{ 'akten.historyAdd.button' | transloco }}
                      </button>
                    </span>
                  }
                </div>
                <div class="card-b">
                  @if (historyLoading()) {
                    <p class="muted">{{ 'akten.loading' | transloco }}</p>
                  } @else if (historyError()) {
                    <p>
                      {{ 'akten.error' | transloco }}
                      <button type="button" class="btn-retry" (click)="retryTab()">{{ 'akten.retry' | transloco }}</button>
                    </p>
                  } @else {
                    @for (h of history(); track h.id) {
                      <div class="hist">
                        <span class="hist-dot"></span>
                        <span class="hist-body">
                          <span class="hist-desc">{{ h.changeDescription }}</span>
                          <span class="hist-meta">{{ h.changeDate | date: 'dd.MM.yyyy HH:mm' }} · {{ h.principal }}</span>
                        </span>
                      </div>
                    } @empty {
                      <p class="muted">{{ 'akten.noHistory' | transloco }}</p>
                    }
                  }
                </div>
              </div>
            }
          </div>
          } @else {
            <p class="empty detail-empty">{{ 'akten.selectHint' | transloco }}</p>
          }
        }
      </section>
    </div>

    @if (!docWide()) {
      <jl-document-preview [doc]="previewDoc()" (closed)="previewDoc.set(null)" (documentAdded)="reloadDetail()" />
    }

    @if (sendDialog(); as sd) {
      @if (sd.kind === 'email') {
        <jl-email-compose [mailboxes]="sd.mailboxes" [mailboxId]="sd.mailboxId" mode="new"
                          [presetCase]="sd.caseRef" [presetFolderId]="sd.folderId" [presetDocuments]="sd.docs"
                          [recipientHints]="sd.emailHints" (sent)="onSendDone()" (closed)="sendDialog.set(null)" />
      } @else {
        <jl-bea-compose [senderSafeId]="sd.safeId" [senderLabel]="sd.senderLabel" mode="new"
                        [presetCase]="sd.caseRef" [presetFolderId]="sd.folderId" [presetDocuments]="sd.docs"
                        [recipientHints]="sd.beaHints" (sent)="onSendDone()" (draftSaved)="onSendDone()" (closed)="sendDialog.set(null)" />
      }
    }

    @if (editingCase(); as ed) {
      <jl-case-editor [caseData]="ed.data" (save)="onSaveCase($event)" (close)="editingCase.set(null)" />
    }
    @if (historyAdding() && selectedId(); as hid) {
      <jl-history-add-dialog [caseId]="hid" (saved)="historyAdding.set(false); loadHistory()" (close)="historyAdding.set(false)" />
    }
    @if (partyAdding()) {
      <jl-party-add [parties]="selected()?.parties ?? []" [caseId]="selectedId() ?? ''"
                    (save)="onAddParty($event)" (close)="partyAdding.set(false)" />
    }
    @if (editingParty(); as p) {
      <jl-party-editor [party]="p" [caseId]="selectedId() ?? ''"
                       (save)="onSaveParty($event)" (close)="editingParty.set(null)" />
    }
    @if (eventEditor(); as ee) {
      <jl-event-editor [event]="ee.event" [presetCase]="ee.event ? null : presetCaseRef()"
                       (save)="onSaveEvent($event)" (remove)="onDeleteEvent($event)"
                       (close)="eventEditor.set(null)" (openCase)="eventEditor.set(null)" />
    }
    @if (editingTimesheet(); as te) {
      <jl-timesheet-editor [sheet]="te.sheet" (save)="onSaveTimesheet($event)" (close)="editingTimesheet.set(null)" />
    }
    @if (detailTimesheet(); as td) {
      <jl-timesheet-detail [sheet]="td" [positions]="td.positions" [busyId]="positionBusy()"
                           (startTimer)="openStartPosition(td)" (addManual)="openManualPosition(td)"
                           (editPosition)="openEditPosition(td, $event)" (stopPosition)="stopRunning(td, $event)"
                           (deletePosition)="confirmDeletePosition(td, $event)"
                           (close)="detailTimesheetId.set(null)" />
    }
    @if (positionEditor(); as pe) {
      <jl-position-editor [mode]="pe.mode" [timesheetId]="pe.timesheetId" [position]="pe.position"
                          [busy]="positionSaving()" [error]="positionError()"
                          (save)="onSavePosition($event)" (close)="positionEditor.set(null)" />
    }
    @if (quickStopped(); as qp) {
      <jl-timesheet-quick-stop [position]="qp" (closed)="quickStopped.set(null); $event && onQuickTracking(true)" />
    }
    @if (editingAccountEntry(); as ae) {
      <jl-account-entry-editor [entry]="ae.entry" [contacts]="accountContacts()" [invoices]="accountInvoiceOptions()"
                               (save)="onSaveAccountEntry($event)" (close)="editingAccountEntry.set(null)" />
    }
    @if (editingInvoice(); as ie) {
      <jl-invoice-editor [entry]="ie.entry" [types]="invoiceTypes()" [pools]="invoicePools()"
                         [contacts]="accountContacts()" [caseId]="selectedId() ?? ''"
                         (save)="onSaveInvoice($event)" (close)="editingInvoice.set(null)" />
    }
    @if (invoicePositionsFor(); as ip) {
      <jl-invoice-positions [invoiceId]="ip.id" [invoiceLabel]="ip.label"
                            (changed)="reloadInvoices()" (close)="invoicePositionsFor.set(null)" />
    }
    @if (editingPayment(); as pe) {
      <jl-payment-editor [entry]="pe.entry" [contacts]="accountContacts()" [caseId]="selectedId() ?? ''"
                         [currentUser]="currentUser()"
                         (save)="onSavePayment($event)" (close)="editingPayment.set(null)" />
    }
    @if (folderDialog()) {
      <div class="ov-backdrop" (click)="folderDialog.set(false)"></div>
      <div class="ov-dialog" role="dialog" aria-modal="true">
        <header class="ov-dh">
          <h2>{{ 'akten.docs.newFolder' | transloco }}</h2>
          <button type="button" class="ov-x" (click)="folderDialog.set(false)" [attr.aria-label]="'akten.editor.cancel' | transloco">
            <jl-icon name="close" [size]="18" />
          </button>
        </header>
        <div class="ov-db">
          <label class="ov-fld">
            <span class="ov-lbl">{{ 'akten.docs.folderName' | transloco }}</span>
            <input type="text" [ngModel]="newFolderName()" (ngModelChange)="newFolderName.set($event)" (keydown.enter)="createFolder()" />
          </label>
          <label class="ov-fld">
            <span class="ov-lbl">{{ 'akten.docs.parentFolder' | transloco }}</span>
            <select [ngModel]="newFolderParent()" (ngModelChange)="newFolderParent.set($event)">
              @for (f of docFolderOptions(); track f.id) {
                <option [value]="f.id">{{ f.isRoot ? ('akten.docs.root' | transloco) : f.name }}</option>
              }
            </select>
          </label>
        </div>
        <footer class="ov-df">
          <span class="ov-spacer"></span>
          <button type="button" class="ov-btn" (click)="folderDialog.set(false)">{{ 'akten.editor.cancel' | transloco }}</button>
          <button type="button" class="ov-btn primary" [disabled]="!newFolderName().trim() || folderBusy() === 'create'" (click)="createFolder()">{{ 'akten.docs.createBtn' | transloco }}</button>
        </footer>
      </div>
    }
    @if (templateDialog()) {
      <div class="ov-backdrop" (click)="templateDialog.set(false)"></div>
      <div class="ov-dialog" role="dialog" aria-modal="true">
        <header class="ov-dh">
          <h2>{{ 'akten.docs.applyTemplate' | transloco }}</h2>
          <button type="button" class="ov-x" (click)="templateDialog.set(false)" [attr.aria-label]="'akten.editor.cancel' | transloco">
            <jl-icon name="close" [size]="18" />
          </button>
        </header>
        <div class="ov-db">
          @if (folderTemplates().length === 0) {
            <p class="ov-lbl">{{ 'akten.docs.noTemplates' | transloco }}</p>
          } @else {
            <label class="ov-fld">
              <span class="ov-lbl">{{ 'akten.docs.template' | transloco }}</span>
              <select [ngModel]="selectedTemplateId()" (ngModelChange)="selectedTemplateId.set($event)">
                @for (t of folderTemplates(); track t.id) {
                  <option [value]="t.id">{{ t.name }}</option>
                }
              </select>
            </label>
            <p class="ov-hint">{{ 'akten.docs.applyTemplateHint' | transloco }}</p>
          }
        </div>
        <footer class="ov-df">
          <span class="ov-spacer"></span>
          <button type="button" class="ov-btn" (click)="templateDialog.set(false)">{{ 'akten.editor.cancel' | transloco }}</button>
          <button type="button" class="ov-btn primary" [disabled]="!selectedTemplateId() || folderBusy() === 'apply'" (click)="applyTemplate()">{{ 'akten.docs.applyBtn' | transloco }}</button>
        </footer>
      </div>
    }
    @if (linkDialog(); as ld) {
      <div class="ov-backdrop" (click)="closeLinkDialog()"></div>
      <div class="ov-dialog" role="dialog" aria-modal="true">
        <header class="ov-dh">
          <h2>{{ (ld.link ? 'akten.links.editTitle' : 'akten.links.addTitle') | transloco }}</h2>
          <button type="button" class="ov-x" (click)="closeLinkDialog()" [attr.aria-label]="'akten.editor.cancel' | transloco">
            <jl-icon name="close" [size]="18" />
          </button>
        </header>
        <div class="ov-db">
          @if (ld.link; as l) {
            <p class="ov-hint"><b>{{ l.linkedCaseFileNumber }}</b> {{ l.linkedCaseName }}</p>
          } @else {
            <label class="ov-fld">
              <span class="ov-lbl">{{ 'akten.links.case' | transloco }}</span>
              <input type="search" [value]="linkTerm()" (input)="onLinkSearch($any($event.target).value)"
                     [placeholder]="'akten.links.searchPlaceholder' | transloco" />
            </label>
            @if (linkResults().length) {
              <div class="lnk-hits">
                @for (c of linkResults(); track c.id) {
                  <button type="button" class="lnk-hit" [class.on]="linkTarget()?.id === c.id" (click)="pickLinkTarget(c)">
                    <b>{{ c.fileNumber }}</b> {{ c.name }}
                  </button>
                }
              </div>
            } @else if (linkTerm().trim().length >= 2) {
              <p class="ov-hint">{{ 'akten.links.noResults' | transloco }}</p>
            } @else {
              <p class="ov-hint">{{ 'akten.links.typeToSearch' | transloco }}</p>
            }
          }
          <label class="ov-fld">
            <span class="ov-lbl">{{ 'akten.links.description' | transloco }}</span>
            <input type="text" [ngModel]="linkDescription()" (ngModelChange)="linkDescription.set($event)"
                   [placeholder]="'akten.links.descriptionHint' | transloco" (keydown.enter)="saveLink()" />
          </label>
          @if (linkError()) { <p class="ov-error">{{ linkError() }}</p> }
        </div>
        <footer class="ov-df">
          <span class="ov-spacer"></span>
          <button type="button" class="ov-btn" (click)="closeLinkDialog()">{{ 'akten.editor.cancel' | transloco }}</button>
          <button type="button" class="ov-btn primary" [disabled]="linkSaving() || (!ld.link && !linkTarget())" (click)="saveLink()">
            {{ (ld.link ? 'akten.links.saveBtn' : 'akten.links.addBtn') | transloco }}
          </button>
        </footer>
      </div>
    }

    @if (officeDoc(); as od) {
      <div class="office-ov-backdrop"></div>
      <div class="office-ov" role="dialog" aria-modal="true">
        <header class="office-ov-head">
          <jl-icon name="edit" [size]="16" />
          <h2>{{ od.name }}</h2>
          <span class="office-ov-spacer"></span>
          <button type="button" class="office-ov-btn" (click)="popOutOffice(od, 'tab')">
            <jl-icon name="external" [size]="15" /> {{ 'akten.docs.office.openInTab' | transloco }}
          </button>
          <button type="button" class="office-ov-btn" (click)="popOutOffice(od, 'window')">
            <jl-icon name="external" [size]="15" /> {{ 'akten.docs.office.openInWindow' | transloco }}
          </button>
          <button type="button" class="office-ov-x" (click)="officeDoc.set(null)" [attr.aria-label]="'akten.docs.close' | transloco">
            <jl-icon name="close" [size]="18" />
          </button>
        </header>
        <div class="office-ov-body">
          <jl-office-editor [documentId]="od.id" />
        </div>
      </div>
    }
  `,
  styleUrl: './akten.component.css',
})
export class AktenComponent {
  protected readonly cases = inject(CasesService);
  protected readonly pins = inject(PinsService);
  private readonly documents = inject(DocumentContentService);
  private readonly tagDefinitions = inject(TagDefinitionService);
  private readonly calendar = inject(CalendarService);
  private readonly transloco = inject(TranslocoService);
  private readonly auth = inject(AuthService);
  private readonly profile = inject(ProfileService);
  private readonly emailApi = inject(EmailService);
  private readonly beaApi = inject(BeaService);
  private readonly contactsApi = inject(ContactsService);
  private readonly documentSearch = inject(DocumentsService);
  private readonly beaState$ = toObservable(this.beaApi.sessionState);
  protected readonly tracking = inject(TimesheetTrackingService);
  private readonly customFieldsSvc = inject(CustomFieldsService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly office = inject(OfficeConfigService);

  /** The document currently open in the in-browser Office editor overlay (null = closed). */
  protected readonly officeDoc = signal<{ id: string; name: string } | null>(null);

  /** Whether a document may be edited in the browser (a document server is configured + the type is editable). */
  protected canEditInBrowser(doc: CaseDocument): boolean {
    return this.office.enabled() && OFFICE_EDITABLE_EXT.has(doc.ext);
  }

  /** Opens the in-browser Office editor overlay for a document. */
  protected openOfficeEditor(doc: CaseDocument): void {
    this.officeDoc.set({ id: doc.id, name: doc.name });
  }

  /** Moves the current editor into a separate browser tab or window (so several documents stay open). */
  protected popOutOffice(od: { id: string; name: string }, target: 'tab' | 'window'): void {
    const url = new URL(`office/${encodeURIComponent(od.id)}?name=${encodeURIComponent(od.name)}`, document.baseURI).href;
    window.open(url, '_blank', target === 'window' ? 'popup=yes,width=1280,height=860' : '');
    this.officeDoc.set(null);
  }

  /** Configured (non-empty) custom fields for cases (shown in the overview + editor). */
  protected readonly caseCustomFields = signal<CustomField[]>([]);
  /** Configured (non-empty) custom fields for parties (shown in the parties tab + editor). */
  protected readonly partyCustomFields = signal<CustomField[]>([]);
  /** Reads a case's or party's custom-field value by slot key. */
  protected cfVal(obj: unknown, key: string): string {
    return (obj as Record<string, string> | null)?.[key] ?? '';
  }

  protected readonly tabs: CaseTab[] = ['overview', 'documents', 'parties', 'deadlines', 'finance', 'zeiten', 'history'];
  protected readonly filters: CaseFilter[] = ['all', 'open', 'closed'];

  protected readonly filter = signal<CaseFilter>('all');
  protected readonly search = signal('');
  protected readonly activeTab = signal<CaseTab>('overview');
  protected readonly selectedId = signal<string | null>(null);
  protected readonly selected = signal<CaseDetail | null>(null);
  protected readonly detailLoading = signal(false);

  // Document preview — shown in the side panel on wide screens, else the overlay.
  protected readonly previewDoc = signal<PreviewDoc | null>(null);
  /** True when the viewport is wide enough for the side preview panel (else the preview is an overlay). */
  private readonly wideQuery = typeof window !== 'undefined' && window.matchMedia
    ? window.matchMedia('(min-width: 1200px)') : null;
  protected readonly docWide = signal(this.wideQuery?.matches ?? false);
  /** A document id from a ?doc= deep link, opened once its case detail has loaded. */
  private pendingDocId: string | null = null;
  /** Whether the pending document is only marked in the list (?mark=) instead of opened (?doc=). */
  private pendingDocMark = false;
  /** Tab from a ?tab= deep link, until its case is selected. */
  private pendingTab: CaseTab | null = null;

  // Documents tab: folder navigation. Multiple folders can be viewed at once (like the Swing
  // client) — docFolderSel holds the selected folder ids (default: all). docMobilePane drives the
  // phone drill-down. The 'folder' sort is only offered because several folders can be shown.
  protected readonly docFolderSel = signal<Set<string>>(new Set());
  /** Ids of documents ticked for bulk actions (multi-select), independent of folder/search filtering. */
  protected readonly docSel = signal<Set<string>>(new Set());
  protected readonly docMobilePane = signal<'folders' | 'list'>('folders');
  protected readonly sortKeys: DocSortKey[] = ['name', 'date', 'received', 'size', 'type', 'favorite', 'folder'];
  /** Ids of parent documents whose attachments are collapsed (parents are expanded by default). */
  protected readonly docCollapsed = signal<Set<string>>(new Set());
  /** Documents edited in the "Eigenschaften" dialog (one = single, several = bulk); null = closed. */
  /** Documents to duplicate, copy, move or save as templates. */
  protected readonly transferDialog = signal<{ docs: CaseDocument[]; mode: TransferMode } | null>(null);
  private readonly exports = inject(ExportService);
  protected readonly downloading = signal(false);
  /** Whether the dialog to export several cases is open. */
  protected readonly caseExport = signal(false);
  protected readonly noteDialog = signal(false);
  /** The voice memo dialog, with the document to edit or null for a new memo. */
  protected readonly voiceMemo = signal<{ doc: CaseDocument | null } | null>(null);
  protected readonly pdfDialog = signal<{ docs: CaseDocument[]; tool: PdfTool } | null>(null);
  protected readonly metaDialogDocs = signal<CaseDocument[] | null>(null);
  /** Document whose linked instant messages are shown; null = closed. */
  protected readonly msgDialogDoc = signal<CaseDocument | null>(null);
  /** Free-text filter over the case's documents (by name/tag). When set it searches case-wide. */
  protected readonly docSearch = signal('');
  /** Whether {@link docSearch} also covers the document contents; remembered per user. */
  protected readonly docFulltext = signal(false);
  private readonly docHits = signal<{ key: string; state: 'loading' | 'ready' | 'error'; snippets: Map<string, string> } | null>(null);
  /** The content search to run: case and term, or null when there is none. */
  private readonly docHitsQuery = computed(() => {
    const id = this.selectedId(), term = this.docSearch().trim();
    return this.docFulltext() && id && term ? { id, term, key: `${id} ${term}` } : null;
  });
  /** The content hits for the current term only, never those of a former one. */
  private readonly currentDocHits = computed(() => {
    const q = this.docHitsQuery(), hits = this.docHits();
    return q && hits?.key === q.key ? hits : null;
  });
  protected readonly docHitsState = computed(() => this.docHitsQuery() ? this.currentDocHits()?.state ?? 'loading' : null);
  /** Document to point out after coming from the document search. */
  protected readonly markedDocId = signal<string | null>(null);

  // Overview extras (labels, permissions, messages) — loaded eagerly with the case (overview is
  // the default tab). null while loading, [] when loaded/empty.
  protected readonly caseTags = signal<CaseTag[] | null>(null);
  protected readonly caseGroups = signal<CaseGroup[] | null>(null);
  protected readonly caseMessages = signal<CaseMessage[] | null>(null);
  protected readonly caseLinks = signal<CaseLink[] | null>(null);

  // Verknüpfte Akten: the add/edit dialog (`link` = the link whose description is edited, null =
  // add a new link; the whole signal is null when the dialog is closed) plus its picker state.
  protected readonly linkDialog = signal<{ link: CaseLink | null } | null>(null);
  protected readonly linkTerm = signal('');
  protected readonly linkResults = signal<CaseOverview[]>([]);
  protected readonly linkTarget = signal<CaseOverview | null>(null);
  protected readonly linkDescription = signal('');
  /** The server's message for a rejected link write (e.g. already linked), or null. */
  protected readonly linkError = signal<string | null>(null);
  protected readonly linkSaving = signal(false);
  /** Id of the link currently being removed, or null. */
  protected readonly linkRemoving = signal<string | null>(null);
  private readonly linkSearch$ = new Subject<string>();

  // History tab state (lazy-loaded per case)
  protected readonly history = signal<CaseHistoryEntry[] | null>(null);
  protected readonly historyLoading = signal(false);
  protected readonly historyError = signal(false);
  /** True while the "add history entry" dialog is open. */
  protected readonly historyAdding = signal(false);

  // Finance tab state (invoices + payments + case account, lazy-loaded per case)
  protected readonly invoices = signal<CaseInvoice[] | null>(null);
  protected readonly payments = signal<CasePayment[] | null>(null);
  protected readonly accountEntries = signal<AccountEntry[] | null>(null);
  protected readonly financeLoading = signal(false);
  protected readonly financeError = signal(false);
  /** Active sub-view of the finance tab. */
  protected readonly financeView = signal<FinanceView>('invoices');
  protected readonly financeViews: FinanceView[] = ['invoices', 'payments', 'account'];
  /** Account-entry editor ("Buchung"): the entry to edit (null = create), or null when closed. */
  protected readonly editingAccountEntry = signal<{ entry: AccountEntry | null } | null>(null);
  /** Id of the account entry currently being deleted, or null. */
  protected readonly accountDeleting = signal<string | null>(null);
  /** Invoice editor: the invoice to edit (null = create), or null when closed. */
  protected readonly editingInvoice = signal<{ entry: CaseInvoice | null } | null>(null);
  /** Invoice positions dialog: the invoice whose line items are shown, or null when closed. */
  protected readonly invoicePositionsFor = signal<{ id: string; label: string } | null>(null);
  /** Id of the invoice currently being written (delete/mark-paid), or null. */
  protected readonly invoiceBusy = signal<string | null>(null);
  /** Configured invoice types + pools for the editor (cached in the service). */
  protected readonly invoiceTypes = signal<InvoiceType[]>([]);
  protected readonly invoicePools = signal<InvoicePool[]>([]);
  /** Payment editor: the payment to edit (null = create), or null when closed. */
  protected readonly editingPayment = signal<{ entry: CasePayment | null } | null>(null);
  /** Id of the payment currently being written (delete), or null. */
  protected readonly paymentBusy = signal<string | null>(null);

  // Zeiten (time tracking) tab state — the case's timesheets (open + closed) with their positions.
  protected readonly timesheets = signal<TimesheetView[] | null>(null);
  protected readonly timesheetsLoading = signal(false);
  protected readonly timesheetsError = signal(false);
  /** Show all timesheets, only open or only closed. */
  protected readonly zeitenFilter = signal<ZeitenFilter>('all');
  protected readonly zeitenFilters: ZeitenFilter[] = ['all', 'open', 'closed'];
  /** Timesheet (project) editor: holds the sheet to edit (null = create), or null when closed. */
  protected readonly editingTimesheet = signal<{ sheet: CaseTimesheet | null } | null>(null);
  /** Position (time entry) editor: mode + target timesheet + entry, or null when closed. */
  protected readonly positionEditor = signal<{ mode: PositionMode; timesheetId: string; position: TimesheetPosition | null } | null>(null);
  protected readonly positionSaving = signal(false);
  protected readonly positionError = signal('');
  /** The entry just stopped in the case header, while its follow-up dialog is open. */
  protected readonly quickStopped = signal<TimesheetPosition | null>(null);
  /** Full-list detail dialog: the timesheet id whose entries are shown, or null when closed. */
  protected readonly detailTimesheetId = signal<string | null>(null);
  /** Ticks every second while a timer runs, driving the live-elapsed display. */
  protected readonly nowTick = signal(Date.now());
  /** Id of the timesheet currently being deleted, or null. */
  protected readonly timesheetDeleting = signal<string | null>(null);
  /** Id of the position currently being deleted/stopped, or null. */
  protected readonly positionBusy = signal<string | null>(null);

  // ---- Editing state (Stammdaten / Beteiligte / Dokumente / Kalender) ----
  /** Stammdaten editor: holds the raw case DTO to edit, or null when closed. */
  protected readonly editingCase = signal<{ data: CaseWrite } | null>(null);
  /** True while the defaults for a new case (profile, users, groups) are loading. */
  protected readonly newCaseLoading = signal(false);
  /** Authorized groups to apply to the case being created (profile default), set after creation. */
  private newCaseAllowedGroups: CaseGroup[] = [];
  /** Add-party dialog open. */
  protected readonly partyAdding = signal(false);
  /** Party being edited (detail fields), or null when closed. */
  protected readonly editingParty = signal<Party | null>(null);
  /** Id of the party currently being removed (disables its button), or null. */
  protected readonly partyRemoving = signal<string | null>(null);
  /** Relationships among the case's parties (both ends are parties); null until the parties tab loads them. */
  protected readonly partyRelations = signal<PartyRelation[] | null>(null);
  /** Address id of the party briefly highlighted after jumping to it from a relationship line. */
  protected readonly flashParty = signal<string | null>(null);
  /**
   * The relationship lines per party (address id), each resolved to that party's point of view: a
   * relationship shows at both of its ends, with the label that applies there, naming the other
   * party with its role(s) in this case.
   */
  protected readonly partyRelationLines = computed(() => {
    const result = new Map<string, PartyRelationLine[]>();
    const parties = this.selected()?.parties ?? [];
    const relations = this.partyRelations() ?? [];
    if (!relations.length) {
      return result;
    }
    const names = new Map<string, string>();
    const roles = new Map<string, string[]>();
    for (const p of parties) {
      if (!p.addressId) { continue; }
      if (!names.has(p.addressId)) { names.set(p.addressId, p.contact || p.contactName || ''); }
      const r = roles.get(p.addressId) ?? [];
      if (p.involvementType && !r.includes(p.involvementType)) { r.push(p.involvementType); }
      roles.set(p.addressId, r);
    }
    for (const rel of relations) {
      const { fromAddressId: from, toAddressId: to } = rel;
      if (!from || !to || from === to || !names.has(from) || !names.has(to)) { continue; }
      for (const [self, other, label] of [[from, to, rel.labelFrom], [to, from, rel.labelTo]]) {
        const lines = result.get(self) ?? [];
        lines.push({
          label, otherAddressId: other, otherName: names.get(other) ?? '',
          otherRoles: (roles.get(other) ?? []).join(', '), color: rel.color, note: rel.note,
        });
        result.set(self, lines);
      }
    }
    return result;
  });
  /** Calendar-entry editor: holds the entry to edit (null = create against this case), or null when closed. */
  protected readonly eventEditor = signal<{ event: CalendarEvent | null } | null>(null);
  protected readonly docUploading = signal(false);
  protected readonly docUploadError = signal(false);
  protected readonly dragOver = signal(false);
  /** Id of the document currently being deleted, or null. */
  protected readonly docDeleting = signal<string | null>(null);
  /** Folder-create dialog open state + its inputs; folderBusy = 'create' | 'apply' | <folderId being deleted> | null. */
  protected readonly folderDialog = signal(false);
  protected readonly newFolderName = signal('');
  protected readonly newFolderParent = signal('');
  protected readonly folderBusy = signal<string | null>(null);
  /** Apply-folder-template dialog: open state, the available templates, and the chosen template id. */
  protected readonly templateDialog = signal(false);
  protected readonly folderTemplates = signal<{ id: string; name: string }[]>([]);
  protected readonly selectedTemplateId = signal('');
  /** True while the case has no real folder structure yet (root folder not created). */
  protected readonly hasNoRootFolder = computed(() => !this.selected()?.rootFolder);
  /** Id of the due date currently being deleted, or null. */
  protected readonly dueDeleting = signal<string | null>(null);

  // Authorized groups + tags editing state (loaded lazily; all-groups/label definitions cached in the service).
  protected readonly allGroups = signal<CaseGroup[]>([]);
  /** The labels that can be assigned to cases and to documents. */
  protected readonly tagDefs = signal(new ConfiguredTags([]));
  protected readonly docTagDefs = signal(new ConfiguredTags([]));
  /** New instant-message composer text. */
  protected readonly messageDraft = signal('');
  /** The current user's login name (message sender / own-bubble detection). */
  protected readonly currentUser = computed(() => this.auth.user()?.username ?? '');

  /** The selected case as a {@link CaseRef} for the event editor's preset (locked) case. */
  protected readonly presetCaseRef = computed<CaseRef | null>(() => {
    const c = this.selected();
    return c ? { id: c.id, fileNumber: c.fileNumber, name: c.name, lawyer: c.lawyer, assistant: c.assistant } : null;
  });

  private autoSelected = false;
  private searchDebounce: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    this.cases.reload();
    this.office.ensureStatus();
    if (this.wideQuery) {
      const onChange = (e: MediaQueryListEvent) => this.docWide.set(e.matches);
      this.wideQuery.addEventListener('change', onChange);
      inject(DestroyRef).onDestroy(() => this.wideQuery?.removeEventListener('change', onChange));
    }
    this.documentSearch.caseFulltext().pipe(catchError(() => of(false)), takeUntilDestroyed()).subscribe((on) => this.docFulltext.set(on));
    toObservable(this.docHitsQuery).pipe(
      debounceTime(300),
      switchMap((q) => !q ? of(null) : this.documentSearch.searchFulltext(q.term, MAX_CASE_HITS, q.id).pipe(
        map((hits) => ({ key: q.key, state: 'ready' as const, snippets: new Map(hits.map((h) => [h.id, h.snippet])) })),
        catchError(() => of({ key: q.key, state: 'error' as const, snippets: new Map<string, string>() })),
      )),
      takeUntilDestroyed(),
    ).subscribe((hits) => this.docHits.set(hits));
    // Editing lookups (cached app-wide in the service): all groups + label definitions.
    this.cases.allGroups().subscribe((g) => this.allGroups.set(g));
    this.tagDefinitions.configured('case').subscribe((d) => this.tagDefs.set(d));
    this.tagDefinitions.configured('document').subscribe((d) => this.docTagDefs.set(d));
    // Invoice types + number-range pools for the invoice editor (cached app-wide in the service).
    this.cases.invoiceTypes().subscribe((t) => this.invoiceTypes.set(t));
    this.cases.invoicePools().subscribe((p) => this.invoicePools.set(p));
    this.customFieldsSvc.labels('case').subscribe((l) => this.caseCustomFields.set(this.customFieldsSvc.configuredFields(l)));
    this.customFieldsSvc.labels('party').subscribe((l) => this.partyCustomFields.set(this.customFieldsSvc.configuredFields(l)));
    // The route param (/cases/:id) is the source of truth for the selected case, so
    // deep links, browser back/forward and in-app navigation all stay in sync.
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const id = params.get('id');
      if (id) {
        this.autoSelected = true;
        if (id !== this.selectedId()) {
          this.select(id);
        }
      } else if (this.selectedId() !== null) {
        this.selectedId.set(null);
        this.selected.set(null);
      }
    });
    // Optional ?doc=<id> deep link (e.g. from the dashboard "Nach Etikett" widget): once the
    // case detail is loaded, switch to the documents tab and open that document's preview.
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      this.pendingDocId = params.get('doc') ?? params.get('mark');
      this.pendingDocMark = params.has('mark') && !params.has('doc');
      this.tryOpenPendingDoc();
      // ?tab=<tab> opens a tab of the case (global search). The query params of a navigation to
      // another case arrive before its id, in which case select() applies the tab.
      this.pendingTab = this.tabs.find((t) => t === params.get('tab')) ?? null;
      if (this.selectedId() === this.route.snapshot.paramMap.get('id')) {
        this.openPendingTab();
      }
    });
    // On wide screens with no deep link, open the first case once the list arrives (once).
    effect(() => {
      const rows = this.cases.overviews();
      if (!this.autoSelected && rows.length && this.selectedId() === null && window.innerWidth > 680) {
        this.autoSelected = true;
        this.router.navigate(['/cases', rows[0].id], { replaceUrl: true });
      }
    });
    // Debounced case search for the "verknüpfte Akten" picker (the case itself is never offered).
    this.linkSearch$.pipe(
      debounceTime(250), distinctUntilChanged(),
      switchMap((q) => q.trim().length < 2 ? of([] as CaseOverview[]) : this.cases.searchCases(q.trim(), 15)),
      takeUntilDestroyed(),
    ).subscribe((rows) => this.linkResults.set((rows ?? []).filter((c) => c.id !== this.selectedId())));
    // Drive the running-timer display: re-stamp "now" every second while a timer is live.
    interval(1000).pipe(takeUntilDestroyed()).subscribe(() => {
      if (this.activeTab() === 'zeiten' && this.hasRunningPosition()) {
        this.nowTick.set(Date.now());
      }
    });
  }

  // ----- Documents tab: folders + sorting -----

  /** The case's root folder id ('' when the case has no folder tree). */
  private docRootId(): string {
    return this.selected()?.rootFolder?.id ?? '';
  }

  /** True when a folder id denotes the root ('' sentinel or the actual root id). */
  private isRootFolder(folderId: string): boolean {
    return folderId === '' || folderId === this.docRootId();
  }

  /**
   * The folder a document effectively lives in: root documents may carry no folder id or the root
   * folder's own id, so both collapse to the root id used in the folder rows / selection set.
   */
  private effectiveFolderId(doc: CaseDocument): string {
    return this.isRootFolder(doc.folderId) ? this.docRootId() : doc.folderId;
  }

  /** The folder tree flattened to indented rows (children alphabetical), each with a doc count. */
  protected docFolderRows(): DocFolderRow[] {
    const detail = this.selected();
    if (!detail) { return []; }
    const rows: DocFolderRow[] = [];
    const visit = (folder: DocFolder, depth: number, isRoot: boolean) => {
      rows.push({
        id: folder.id,
        name: folder.name,
        depth,
        count: detail.documents.filter((d) => this.effectiveFolderId(d) === folder.id).length,
        isRoot,
      });
      [...folder.children]
        .sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }))
        .forEach((c) => visit(c, depth + 1, false));
    };
    if (detail.rootFolder) {
      visit(detail.rootFolder, 0, true);
    } else {
      rows.push({ id: '', name: '', depth: 0, count: detail.documents.length, isRoot: true });
    }
    return rows;
  }

  protected isFolderSelected(id: string): boolean {
    return this.docFolderSel().has(id);
  }

  /** Toggles one folder in/out of the current selection. */
  protected toggleFolder(id: string): void {
    const next = new Set(this.docFolderSel());
    if (next.has(id)) { next.delete(id); } else { next.add(id); }
    this.docFolderSel.set(next);
  }

  protected allFolderIds(): string[] {
    return this.docFolderRows().map((f) => f.id);
  }

  protected allFoldersSelected(): boolean {
    const ids = this.allFolderIds();
    const sel = this.docFolderSel();
    return ids.length > 0 && ids.every((id) => sel.has(id));
  }

  /** Selects every folder, or clears the selection when everything is already selected. */
  protected toggleAllFolders(): void {
    this.docFolderSel.set(this.allFoldersSelected() ? new Set() : new Set(this.allFolderIds()));
  }

  /** id -> folder name (leaf), for the per-document folder label when several folders are shown. */
  private folderNameMap(): Map<string, string> {
    const m = new Map<string, string>();
    const walk = (f: DocFolder) => { m.set(f.id, f.name); f.children.forEach(walk); };
    const root = this.selected()?.rootFolder;
    if (root) { walk(root); } else { m.set('', ''); }
    return m;
  }

  /** id -> full folder path ("Dokumente / Gericht"), used for the "Folder" sort. */
  private folderPathMap(): Map<string, string> {
    const m = new Map<string, string>();
    const walk = (f: DocFolder, prefix: string) => {
      const path = prefix ? `${prefix} / ${f.name}` : f.name;
      m.set(f.id, path);
      f.children.forEach((c) => walk(c, path));
    };
    const root = this.selected()?.rootFolder;
    if (root) { walk(root, ''); } else { m.set('', ''); }
    return m;
  }

  /** Leaf folder name of a document (shown on rows when the selection spans several folders). */
  protected docFolderLabel(doc: CaseDocument): string {
    return this.folderNameMap().get(this.effectiveFolderId(doc)) ?? '';
  }

  /** Matches a document against a lower-cased search term (file name, title, keywords, correspondent or any tag). */
  private matchesSearch(doc: CaseDocument, term: string): boolean {
    return doc.name.toLowerCase().includes(term)
      || doc.title.toLowerCase().includes(term)
      || doc.correspondentName.toLowerCase().includes(term)
      || doc.keywords.some((k) => k.toLowerCase().includes(term))
      || doc.tags.some((t) => t.toLowerCase().includes(term));
  }

  /** The title shown for a document ("Bezeichnung", else the file name). */
  protected displayTitle(doc: CaseDocument): string {
    return docDisplayTitle(doc);
  }

  /** ↘ for incoming, ↗ for outgoing correspondents. */
  protected corrArrow(doc: CaseDocument): string {
    return doc.correspondentDirection === CORRESPONDENT_OUT ? '↗' : doc.correspondentDirection === CORRESPONDENT_IN ? '↘' : '';
  }

  protected corrTitle(doc: CaseDocument): string {
    const key = doc.correspondentDirection === CORRESPONDENT_OUT ? 'akten.docs.meta.dirOut' : 'akten.docs.meta.dirIn';
    return `${this.transloco.translate(key)}: ${doc.correspondentName}`;
  }

  /**
   * The visible documents as display rows with their hierarchy: attachments are listed indented
   * below their parent (in the active sort order) unless the parent is collapsed. An attachment
   * whose parent is not visible (other folder, filtered out) is shown at top level with a hint
   * naming its parent.
   */
  protected docRows(): DocRow[] {
    const vis = this.visibleDocs();
    const all = this.selected()?.documents ?? [];
    const byId = new Map(all.map((d) => [d.id, d] as const));
    const visIds = new Set(vis.map((d) => d.id));
    const childCount = new Map<string, number>();
    for (const d of all) {
      if (d.parentId && byId.has(d.parentId)) { childCount.set(d.parentId, (childCount.get(d.parentId) ?? 0) + 1); }
    }
    const visChildren = new Map<string, CaseDocument[]>();
    for (const d of vis) {
      if (d.parentId && visIds.has(d.parentId) && d.parentId !== d.id) {
        const list = visChildren.get(d.parentId) ?? [];
        list.push(d);
        visChildren.set(d.parentId, list);
      }
    }
    const collapsed = this.docCollapsed();
    const rows: DocRow[] = [];
    const placed = new Set<string>();
    const walk = (d: CaseDocument, depth: number, parentHint: string) => {
      if (placed.has(d.id)) { return; }
      placed.add(d.id);
      const kids = visChildren.get(d.id) ?? [];
      const expanded = !collapsed.has(d.id);
      rows.push({ doc: d, depth, childCount: childCount.get(d.id) ?? 0, hasVisibleChildren: kids.length > 0, expanded, parentHint });
      if (expanded) { kids.forEach((k) => walk(k, depth + 1, '')); }
    };
    for (const d of vis) {
      if (d.parentId && visIds.has(d.parentId)) { continue; }
      const parent = d.parentId ? byId.get(d.parentId) : undefined;
      walk(d, 0, parent ? docDisplayTitle(parent) : '');
    }
    // Safety net for broken relations (cycles): anything not placed yet is shown at top level.
    for (const d of vis) {
      if (!placed.has(d.id) && !this.isHiddenByCollapse(d, byId, collapsed, visIds)) { walk(d, 0, ''); }
    }
    return rows;
  }

  /** True when one of the document's visible ancestors is collapsed. */
  private isHiddenByCollapse(d: CaseDocument, byId: Map<string, CaseDocument>, collapsed: Set<string>, visIds: Set<string>): boolean {
    const seen = new Set<string>();
    let p = d.parentId;
    while (p && visIds.has(p) && !seen.has(p)) {
      if (collapsed.has(p)) { return true; }
      seen.add(p);
      p = byId.get(p)?.parentId ?? '';
    }
    return false;
  }

  protected toggleDocExpanded(id: string, ev: Event): void {
    ev.stopPropagation();
    const next = new Set(this.docCollapsed());
    if (next.has(id)) { next.delete(id); } else { next.add(id); }
    this.docCollapsed.set(next);
  }

  /** Opens the "Eigenschaften" dialog for one or several documents. */
  protected openDocProperties(docs: CaseDocument[]): void {
    if (docs.length) { this.metaDialogDocs.set(docs); }
  }

  protected openTransfer(docs: CaseDocument[], mode: TransferMode): void {
    const usable = mode === 'template' ? docs.filter((d) => isTemplateFile(d.ext)) : docs;
    if (usable.length) { this.transferDialog.set({ docs: usable, mode }); }
  }

  protected onDocsTransferred(): void {
    const transfer = this.transferDialog();
    if (transfer?.mode === 'move' && transfer.docs.some((d) => d.id === this.previewDoc()?.id)) { this.previewDoc.set(null); }
    this.onBulkChanged();
  }

  /** Opens a PDF tool; documents it can not process are left out (merging lists them itself). */
  protected openPdfTool(docs: CaseDocument[], tool: PdfTool): void {
    const usable = tool === 'merge' ? docs : docs.filter((d) => isPdf(d.ext) || (tool === 'encrypt' && isConvertible(d.ext)));
    if (usable.length) { this.pdfDialog.set({ docs: usable, tool }); }
  }

  protected onPdfToolDone(): void {
    // an overwritten document has to be loaded again
    if (this.pdfDialog()?.docs.some((d) => d.id === this.previewDoc()?.id)) { this.previewDoc.set(null); }
    this.onBulkChanged();
  }

  protected onDocPropertiesSaved(): void {
    const bulk = (this.metaDialogDocs()?.length ?? 0) > 1;
    this.metaDialogDocs.set(null);
    if (bulk) { this.onBulkChanged(); } else { this.reloadDetail(); }
  }

  /** Shows the instant messages linked to a document. */
  protected openDocMessages(doc: CaseDocument, ev?: Event): void {
    ev?.stopPropagation();
    this.msgDialogDoc.set(doc);
  }

  protected clearDocSearch(): void {
    this.docSearch.set('');
  }

  /** File-type category derived from the extension (drives the row icon + its colour). */
  protected docKind(doc: CaseDocument): string {
    return fileKind(doc.ext);
  }

  /** The glyph name for a file-type category (generic 'doc' as the fallback). */
  protected kindIcon(kind: string): string {
    return kindGlyph(kind as ReturnType<typeof fileKind>);
  }

  /** When exactly one folder is selected, its display row (else null) — drives the list heading. */
  protected singleSelectedFolder(): DocFolderRow | null {
    const sel = this.docFolderSel();
    if (sel.size !== 1) { return null; }
    return this.docFolderRows().find((f) => sel.has(f.id)) ?? null;
  }

  /** True when documents should show their folder (search results or a multi-folder selection). */
  protected showFolderColumn(): boolean {
    return this.docSearch().trim().length > 0 || this.docFolderSel().size > 1;
  }

  /**
   * The documents to list: while a search term is present it filters the whole case (by name and
   * tags) ignoring the folder selection; otherwise the documents of the selected folders. Sorted
   * by the active criterion/direction.
   */
  protected visibleDocs(): CaseDocument[] {
    const detail = this.selected();
    if (!detail) { return []; }
    const term = this.docSearch().trim().toLowerCase();
    const hits = this.currentDocHits()?.snippets;
    const sel = this.docFolderSel();
    const docs = term
      ? detail.documents.filter((d) => this.matchesSearch(d, term) || hits?.has(d.id))
      : detail.documents.filter((d) => sel.has(this.effectiveFolderId(d)));
    const { key, dir } = this.cases.docSort();
    const mode = this.cases.docDateMode();
    const mul = dir === 'asc' ? 1 : -1;
    const paths = key === 'folder' ? this.folderPathMap() : null;
    return docs.sort((a, b) => {
      let p: number;
      if (paths) {
        const pa = paths.get(this.effectiveFolderId(a)) ?? '';
        const pb = paths.get(this.effectiveFolderId(b)) ?? '';
        p = pa.localeCompare(pb, undefined, { sensitivity: 'base' });
      } else {
        p = comparePrimary(a, b, key, mode);
      }
      p *= mul;
      return p !== 0 ? p : a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
    });
  }

  /** Toggles the sort direction when re-clicking the active criterion, else switches criterion. */
  protected toggleSort(key: DocSortKey): void {
    const cur = this.cases.docSort();
    if (cur.key === key) {
      this.cases.docSort.set({ key, dir: cur.dir === 'asc' ? 'desc' : 'asc' });
    } else {
      // Sensible default direction: newest/biggest/favourites first, names/types A→Z.
      const dir = key === 'date' || key === 'size' ? 'desc' : 'asc';
      this.cases.docSort.set({ key, dir });
    }
  }

  /** The ▲/▼ marker for the active sort criterion (empty for the others). */
  protected sortArrow(key: DocSortKey): string {
    const s = this.cases.docSort();
    return s.key === key ? (s.dir === 'asc' ? ' ▲' : ' ▼') : '';
  }

  protected toggleDateMode(): void {
    this.cases.docDateMode.set(this.cases.docDateMode() === 'change' ? 'creation' : 'change');
  }

  /** True when the document can be previewed inline / in a new tab (vs. download-only). */
  protected canPreview(doc: CaseDocument): boolean {
    return previewKindOf(doc.ext) !== 'none';
  }

  /**
   * Opens a ?doc= deep-linked document once its case detail is available: selects the documents
   * tab and opens the preview. No-op until both the id and the loaded detail are present.
   */
  private tryOpenPendingDoc(): void {
    const docId = this.pendingDocId;
    if (!docId) { return; }
    const detail = this.selected();
    if (!detail) { return; }
    const doc = detail.documents.find((d) => d.id === docId);
    if (doc) {
      this.pendingDocId = null;
      this.activeTab.set('documents');
      if (this.pendingDocMark) { this.markDoc(doc.id); } else { this.preview(doc); }
    }
  }

  /** Points a document out in the list and scrolls to it. */
  private markDoc(id: string): void {
    this.markedDocId.set(id);
    this.docMobilePane.set('list');
    setTimeout(() => document.querySelector(`[data-doc="${CSS.escape(id)}"]`)?.scrollIntoView({ block: 'center' }), 50);
  }

  protected toggleDocFulltext(): void {
    this.docFulltext.update((on) => !on);
    // the search itself works without the setting being stored
    this.documentSearch.saveCaseFulltext(this.docFulltext()).subscribe({ error: () => { /* not remembered */ } });
  }

  /** The text around the match of the content search, null if there is none. */
  protected docSnippet(doc: CaseDocument): Segment[] | null {
    const snippet = this.currentDocHits()?.snippets.get(doc.id);
    return snippet ? highlightSegments(snippet, this.docSearch()) : null;
  }

  /** Opens the shared preview overlay for a document (download-only kinds just download). */
  protected preview(doc: CaseDocument): void {
    if (previewKindOf(doc.ext) === 'none') {
      this.download(doc);
      return;
    }
    this.previewDoc.set({ id: doc.id, name: doc.name, ext: doc.ext });
  }

  /** Fetches a document's bytes and triggers a browser download with its file name. */
  protected download(doc: CaseDocument): void {
    this.documents.download({ id: doc.id, name: doc.name, ext: doc.ext });
  }

  /** Switches the server-side filter and reloads the first page. */
  protected setFilter(f: CaseFilter): void {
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

  /** Navigates to a case's deep link; the route subscription performs the actual select. */
  protected open(id: string): void {
    this.router.navigate(['/cases', id]);
  }

  private select(id: string): void {
    this.selectedId.set(id);
    this.activeTab.set('overview');
    this.partyRelations.set(null);
    this.detailLoading.set(true);
    this.selected.set(null);
    // Reset the lazily-loaded tab data for the new case.
    this.history.set(null);
    this.historyError.set(false);
    this.invoices.set(null);
    this.payments.set(null);
    this.accountEntries.set(null);
    this.financeError.set(false);
    this.financeView.set('invoices');
    this.timesheets.set(null);
    this.timesheetsError.set(false);
    this.zeitenFilter.set('all');
    this.caseTags.set(null);
    this.caseGroups.set(null);
    this.caseMessages.set(null);
    this.caseLinks.set(null);
    this.closeLinkDialog();
    this.docFolderSel.set(new Set());
    this.docSel.set(new Set());
    this.docMobilePane.set('folders');
    this.docSearch.set('');
    this.markedDocId.set(null);
    this.cases.loadDetail(id).subscribe((detail) => {
      // ignore a stale response if the user already picked another case
      if (this.selectedId() === id) {
        this.selected.set(detail);
        // Default: every folder selected (mirrors the Swing client's initial state).
        this.docFolderSel.set(new Set(collectFolderIds(detail)));
        this.detailLoading.set(false);
        this.tryOpenPendingDoc();
      }
    });
    // Overview extras (labels, permissions, messages, linked cases) load eagerly alongside the detail.
    this.cases.tags(id).subscribe((t) => { if (this.selectedId() === id) { this.caseTags.set(t); } });
    this.cases.allowedGroups(id).subscribe((g) => { if (this.selectedId() === id) { this.caseGroups.set(g); } });
    this.cases.messages(id).subscribe((m) => { if (this.selectedId() === id) { this.caseMessages.set(m); } });
    this.reloadLinks(id);
    this.openPendingTab();
  }

  private openPendingTab(): void {
    const tab = this.pendingTab;
    this.pendingTab = null;
    if (tab && this.selectedId()) {
      this.selectTab(tab);
    }
  }

  /**
   * Re-fetches the current case detail after a write (parties/documents/due dates/master data),
   * preserving the open tab and folder selection. When `refreshList` is set (master-data change)
   * the list is also reloaded so a changed name/status shows there too.
   */
  protected reloadDetail(refreshList = false): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.loadDetail(id).subscribe((detail) => {
      if (this.selectedId() === id && detail) {
        this.selected.set(detail);
      }
    });
    if (refreshList) {
      this.cases.reload();
    }
  }

  /** Flattened folder list for the document "move" dropdown + folder-create parent picker. */
  protected docFolderOptions(): FolderOption[] {
    return this.docFolderRows().map((f) => ({ id: f.id, name: f.name, depth: f.depth, isRoot: f.isRoot }));
  }

  // ----- Dokument-Mehrfachauswahl (multi-select + bulk actions) -----

  protected isDocSelected(id: string): boolean {
    return this.docSel().has(id);
  }

  /** Toggles one document in/out of the bulk selection (without opening it). */
  protected toggleDocSel(id: string, ev?: Event): void {
    ev?.stopPropagation();
    const next = new Set(this.docSel());
    if (next.has(id)) { next.delete(id); } else { next.add(id); }
    this.docSel.set(next);
  }

  /** The selected documents (resolved from the loaded case, so hidden-by-filter ones still count). */
  protected selectedDocs(): CaseDocument[] {
    const sel = this.docSel();
    if (!sel.size) { return []; }
    return (this.selected()?.documents ?? []).filter((d) => sel.has(d.id));
  }

  /** Whether every currently visible document is selected (drives the header select-all box). */
  protected allVisibleSelected(): boolean {
    const vis = this.visibleDocs();
    return vis.length > 0 && vis.every((d) => this.docSel().has(d.id));
  }

  /** Select-all toggle over the visible documents (adds/removes them from the selection). */
  protected toggleSelectAllVisible(): void {
    const vis = this.visibleDocs();
    const next = new Set(this.docSel());
    if (this.allVisibleSelected()) {
      vis.forEach((d) => next.delete(d.id));
    } else {
      vis.forEach((d) => next.add(d.id));
    }
    this.docSel.set(next);
  }

  protected clearDocSel(): void {
    this.docSel.set(new Set());
  }

  /** After a bulk write: reload the case and clear the selection. */
  protected onBulkChanged(): void {
    this.clearDocSel();
    this.reloadDetail();
  }

  // ----- Senden aus der Akte (E-Mail / beA mit Dokumenten als Anhang) -----

  /** Open composer for "send from the case" (desktop: Dokumente per E-Mail / beA senden). */
  protected readonly sendDialog = signal<SendDialogState | null>(null);
  protected readonly sendPreparing = signal(false);
  protected readonly sendError = signal<string | null>(null);

  /**
   * Opens the e-mail or beA composer for the selected documents: preset case + current folder
   * (filing target), the documents as attachments and the parties' addresses / Safe-IDs as
   * one-click recipients. The first configured mailbox / postbox is the sender.
   */
  protected startSend(kind: 'email' | 'bea'): void {
    const c = this.selected();
    const caseRef = this.presetCaseRef();
    if (!c || !caseRef || this.sendPreparing()) { return; }
    const docs = this.selectedDocs().map((d) => ({ id: d.id, name: d.name }));
    const folderId = this.uploadTargetFolder();
    this.sendError.set(null);
    this.sendPreparing.set(true);
    const addressIds = [...new Set(c.parties.map((p) => p.addressId).filter(Boolean))];
    const parties$ = addressIds.length
      ? forkJoin(addressIds.map((id) => this.contactsApi.sendChannels(id)))
      : of([] as ({ name: string; emails: string[]; beaSafeId: string } | null)[]);
    const roleOf = (i: number) => c.parties.find((p) => p.addressId === addressIds[i])?.involvementType ?? '';
    const label = (name: string, i: number) => roleOf(i) ? `${name} (${roleOf(i)})` : name;

    if (kind === 'email') {
      forkJoin({
        boxes: this.emailApi.listMailboxes().pipe(catchError(() => of([] as Mailbox[]))),
        parties: parties$,
      }).subscribe(({ boxes, parties }) => {
        this.sendPreparing.set(false);
        const ordered = this.emailApi.mailboxes() ?? boxes;
        if (!ordered.length) { this.sendError.set(this.transloco.translate('akten.docs.bulk.noMailbox')); return; }
        const hints: RecipientSuggestion[] = [];
        parties.forEach((p, i) => p?.emails.forEach((e) => {
          if (!hints.some((h) => h.email.toLowerCase() === e.toLowerCase())) { hints.push({ label: label(p.name, i), email: e }); }
        }));
        this.sendDialog.set({
          kind, caseRef, folderId, docs, mailboxes: ordered, mailboxId: ordered[0].id, emailHints: hints,
          safeId: '', senderLabel: '', beaHints: [],
        });
      });
    } else {
      this.beaApi.ensureSession();
      const session$ = this.beaState$.pipe(filter((st) => st !== 'loading'), take(1));
      forkJoin({ state: session$, parties: parties$ }).subscribe(({ state, parties }) => {
        this.sendPreparing.set(false);
        const box = this.beaApi.postboxes()[0];
        if (state !== 'ok' || !box) { this.sendError.set(this.transloco.translate('akten.docs.bulk.noPostbox')); return; }
        const hints: { safeId: string; label: string }[] = [];
        parties.forEach((p, i) => {
          if (p?.beaSafeId && !hints.some((h) => h.safeId === p.beaSafeId)) { hints.push({ safeId: p.beaSafeId, label: label(p.name, i) }); }
        });
        this.sendDialog.set({
          kind, caseRef, folderId, docs, mailboxes: [], mailboxId: '', emailHints: [],
          safeId: box.safeId, senderLabel: box.label, beaHints: hints,
        });
      });
    }
  }

  /** After sending from the case: close, clear the selection, reload (filed message + follow-up). */
  protected onSendDone(): void {
    this.sendDialog.set(null);
    this.clearDocSel();
    this.reloadDetail();
  }

  /** Downloads documents, several of them as a ZIP archive. */
  protected downloadDocs(docs: CaseDocument[], pdf: boolean): void {
    if (docs.length === 1 && !pdf) { this.download(docs[0]); return; }
    this.downloading.set(true);
    this.exports.documents(docs.map((d) => d.id), pdf).subscribe({
      next: (notConverted) => {
        this.downloading.set(false);
        if (notConverted) { alert(this.transloco.translate('akten.export.notConverted', { n: notConverted })); }
      },
      error: (e: Error) => { this.downloading.set(false); alert(this.transloco.translate('akten.export.error', { reason: e.message })); },
    });
  }

  /** Merges all documents of the case; the dialog is part of the documents tab. */
  protected exportAsPdf(docs: CaseDocument[]): void {
    this.selectTab('documents');
    this.openPdfTool(docs, 'merge');
  }

  // ----- Ordner (document folders: create / delete) -----

  /** Whether the "Dokument aus Vorlage" dialog is open. */
  protected readonly templateDocDialog = signal(false);

  /** Target folder pre-selected in the "from template" dialog: the current upload target ('' = root). */
  protected uploadTargetFolderId(): string {
    return this.uploadTargetFolder();
  }

  /** Names of a case's documents (duplicate check in the "from template" dialog). */
  protected readonly docNameList = computed(() => (this.selected()?.documents ?? []).map((d) => d.name));

  protected onNoteCreated(followUp: boolean): void {
    this.noteDialog.set(false);
    this.reloadDetail();
    if (followUp) { this.openNewEvent(); }
  }

  protected onVoiceMemoSaved(): void {
    // an edited memo has to be loaded again
    if (this.voiceMemo()?.doc?.id === this.previewDoc()?.id) { this.previewDoc.set(null); }
    this.voiceMemo.set(null);
    this.reloadDetail();
  }

  /** A document was created from a template: close, reload the documents and optionally preview it. */
  protected onDocFromTemplate(res: DocumentFromTemplateResult): void {
    this.templateDocDialog.set(false);
    this.reloadDetail();
    if (res.openPreview) {
      const dot = res.name.lastIndexOf('.');
      const ext = dot > 0 ? res.name.substring(dot + 1).toUpperCase() : '';
      if (previewKindOf(ext) !== 'none') {
        this.previewDoc.set({ id: res.id, name: res.name, ext });
      }
    }
  }

  /** Opens the folder-create dialog, defaulting the parent to the root folder. */
  protected openNewFolder(): void {
    this.newFolderName.set('');
    this.newFolderParent.set(this.docFolderOptions().find((f) => f.isRoot)?.id ?? '');
    this.folderDialog.set(true);
  }

  /** Creates a document folder, then reloads and closes the dialog. */
  protected createFolder(): void {
    const id = this.selectedId();
    const name = this.newFolderName().trim();
    if (!id || !name || this.folderBusy()) {
      return;
    }
    this.folderBusy.set('create');
    this.cases.createFolder(id, name, this.newFolderParent()).subscribe({
      next: () => { this.folderBusy.set(null); this.folderDialog.set(false); this.reloadDetail(); },
      error: () => this.folderBusy.set(null),
    });
  }

  /** Opens the apply-folder-template dialog and (re)loads the available templates. */
  protected openApplyTemplate(): void {
    this.selectedTemplateId.set('');
    this.templateDialog.set(true);
    this.cases.folderTemplates().subscribe((list) => {
      this.folderTemplates.set(list);
      this.selectedTemplateId.set(list[0]?.id ?? '');
    });
  }

  /** Applies the chosen folder template to the case, then reloads and closes the dialog. */
  protected applyTemplate(): void {
    const id = this.selectedId();
    const templateId = this.selectedTemplateId();
    if (!id || !templateId || this.folderBusy()) {
      return;
    }
    this.folderBusy.set('apply');
    this.cases.applyFolderTemplate(id, templateId).subscribe({
      next: () => { this.folderBusy.set(null); this.templateDialog.set(false); this.reloadDetail(); },
      error: () => this.folderBusy.set(null),
    });
  }

  /** Confirms, then deletes a (non-root) document folder and reloads. */
  protected confirmDeleteFolder(f: DocFolderRow): void {
    const id = this.selectedId();
    if (!id || f.isRoot || this.folderBusy()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.docs.deleteFolderConfirm', { name: f.name }))) {
      return;
    }
    this.folderBusy.set(f.id);
    this.cases.deleteFolder(id, f.id).subscribe({
      next: () => { this.folderBusy.set(null); this.reloadDetail(); },
      error: () => this.folderBusy.set(null),
    });
  }

  // ----- Stammdaten (master data) -----

  /** Opens the master-data editor for the current case using its raw (writable) DTO. */
  protected openEditCase(): void {
    const raw = this.cases.rawSelected();
    if (raw) {
      this.editingCase.set({ data: raw });
    }
  }

  /**
   * Opens the master-data editor for a NEW case, prefilled like the desktop ArchiveFilePanel:
   * notice = the profile's default notice, lawyer = the current user if they are a lawyer,
   * assistant = the current user, owner group = the profile's default owner group. The profile's
   * default authorized groups are applied right after creation. The file number is assigned by the
   * server. A failing profile/user/group lookup only drops the respective default.
   */
  protected openNewCase(): void {
    if (this.newCaseLoading()) { return; }
    this.newCaseLoading.set(true);
    forkJoin({
      profile: this.profile.getProfile().pipe(catchError(() => of(null))),
      users: this.cases.users(),
      groups: this.cases.allGroups(),
    }).subscribe(({ profile, users, groups }) => {
      this.newCaseLoading.set(false);
      const me = this.auth.user()?.username ?? '';
      const settings = profile?.settings;
      const owner = groups.find((g) => g.id === settings?.defaultOwnerGroup);
      const allowed = new Set(settings?.defaultAllowedGroups ?? []);
      this.newCaseAllowedGroups = groups.filter((g) => allowed.has(g.id));
      this.editingCase.set({
        data: {
          notice: settings?.defaultNotice ?? '',
          lawyer: users.find((u) => u.principalId === me)?.lawyer ? me : '',
          assistant: me,
          group: owner?.name ?? '',
          archived: 0,
          claimValue: 0,
        },
      });
    });
  }

  /**
   * Persists the edited master data, then closes and reloads the detail + list. A newly created
   * case additionally gets the default authorized groups and is opened in the detail view.
   */
  protected onSaveCase(data: CaseWrite): void {
    const creating = !data.id;
    this.cases.saveCase(data).subscribe({
      next: (saved) => {
        this.editingCase.set(null);
        if (!creating) { this.reloadDetail(true); return; }
        const id = saved?.id;
        const groups = this.newCaseAllowedGroups;
        this.newCaseAllowedGroups = [];
        this.cases.reload();
        if (!id) { return; }
        const open = () => this.open(id);
        if (groups.length) {
          // a failure here leaves the case without the default authorized groups - still open it
          this.cases.setAllowedGroups(id, groups).subscribe({ next: open, error: open });
        } else {
          open();
        }
      },
      error: () => undefined, // keep the dialog open on failure
    });
  }

  // ----- Beteiligte (parties) -----

  /** Links the picked contact to the case as a party, then closes and reloads. */
  protected onAddParty(e: { addressId: string; involvementType: string }): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.addParty({ caseId: id, addressId: e.addressId, involvementType: e.involvementType }).subscribe({
      next: () => { this.partyAdding.set(false); this.reloadDetail(); this.reloadPartyRelations(); },
      error: () => undefined,
    });
  }

  /** Navigates to the linked contact's address-book entry. */
  protected openContact(addressId: string): void {
    this.router.navigate(['/contacts', addressId]);
  }

  /** Persists edited party detail fields, then closes and reloads. */
  protected onSaveParty(update: PartyUpdate): void {
    this.cases.updateParty(update).subscribe({
      next: () => { this.editingParty.set(null); this.reloadDetail(); },
      error: () => undefined,
    });
  }

  /** Confirms, then removes a party from the case and reloads. */
  protected confirmRemoveParty(p: Party): void {
    if (this.partyRemoving()) {
      return;
    }
    const name = p.contact || p.involvementType || '';
    if (!confirm(this.transloco.translate('akten.party.removeConfirm', { name }))) {
      return;
    }
    const id = this.selectedId();
    this.partyRemoving.set(p.id);
    this.cases.removeParty(p.id).subscribe({
      next: () => { this.partyRemoving.set(null); if (this.selectedId() === id) { this.reloadDetail(); this.reloadPartyRelations(); } },
      error: () => this.partyRemoving.set(null),
    });
  }

  // ----- Dokumente (upload / delete) -----

  /** The folder new uploads go into: the selected folder when exactly one (non-root) is selected, else the root. */
  private uploadTargetFolder(): string {
    const sel = this.docFolderSel();
    if (sel.size === 1) {
      const only = [...sel][0];
      return this.isRootFolder(only) ? '' : only;
    }
    return '';
  }

  /** Display name of the current upload target folder (for the dropzone hint); '' means root. */
  protected uploadTargetName(): string {
    const target = this.uploadTargetFolder();
    if (!target) {
      return this.transloco.translate('akten.docs.root');
    }
    return this.findFolderName(this.selected()?.rootFolder ?? null, target) || this.transloco.translate('akten.docs.root');
  }

  /** Which dropzone hint to show (into a named sub-folder vs the root). */
  protected uploadHint(): string {
    return this.uploadTargetFolder() ? 'akten.docs.dropHintFolder' : 'akten.docs.dropHint';
  }

  private findFolderName(node: DocFolder | null, id: string): string {
    if (!node) {
      return '';
    }
    if (node.id === id) {
      return node.name;
    }
    for (const child of node.children) {
      const hit = this.findFolderName(child, id);
      if (hit) {
        return hit;
      }
    }
    return '';
  }

  protected onUpload(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    void this.uploadFiles(files);
  }

  protected onDragOver(event: DragEvent): void {
    if (event.dataTransfer?.types.includes('Files')) {
      event.preventDefault();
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

  /** Uploads the given file(s) into the current target folder, then reloads the detail. */
  private async uploadFiles(files: File[]): Promise<void> {
    const id = this.selectedId();
    if (!files.length || !id) {
      return;
    }
    const folderId = this.uploadTargetFolder();
    this.docUploading.set(true);
    this.docUploadError.set(false);
    let failed = false;
    for (const file of files) {
      try {
        const base64 = await readAsBase64(file);
        await firstValueFrom(this.cases.uploadDocument(id, file.name, base64, folderId));
      } catch {
        failed = true;
      }
    }
    this.docUploading.set(false);
    this.docUploadError.set(failed);
    if (this.selectedId() === id) {
      this.reloadDetail();
    }
  }

  /** Confirms, then deletes a case document and reloads. */
  protected confirmDeleteDoc(doc: CaseDocument): void {
    if (this.docDeleting()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.docs.deleteConfirm', { name: doc.name }))) {
      return;
    }
    const id = this.selectedId();
    this.docDeleting.set(doc.id);
    this.cases.deleteDocument(doc.id).subscribe({
      next: () => { this.docDeleting.set(null); if (this.selectedId() === id) { this.reloadDetail(); } },
      error: () => this.docDeleting.set(null),
    });
  }

  // ----- Kalender / Fristen (create / edit / delete) -----

  /** Max. linked-document names in the paperclip tooltip (the rest is summarised as "… and n more"). */
  protected readonly docsMax = LINKED_DOCS_TOOLTIP_MAX;

  /** Tooltip listing the names of a due date's linked documents. */
  protected docsTitle(docs: LinkedDocument[], moreLabel: string): string {
    return linkedDocsTooltip(docs, moreLabel);
  }

  /** Opens the calendar editor to create a new entry filed against this case. */
  protected openNewEvent(): void {
    this.eventEditor.set({ event: null });
  }

  /** Opens the calendar editor to edit an existing due date (built into a full CalendarEvent). */
  protected openEditDue(d: DueDate): void {
    this.eventEditor.set({ event: this.toCalendarEvent(d) });
  }

  /** Builds the calendar editor's CalendarEvent from a case due date + the current case. */
  private toCalendarEvent(d: DueDate): CalendarEvent {
    const c = this.selected();
    const begin = d.dueDate ? new Date(d.dueDate) : new Date();
    const end = d.endDate ? new Date(d.endDate) : begin;
    return {
      id: d.id,
      type: (d.restType.toLowerCase() as CalendarEventType) || 'followup',
      summary: d.reason,
      description: d.description,
      location: d.location,
      begin,
      end,
      done: d.done,
      assignee: d.assignee,
      reminderMinutes: d.reminderMinutes,
      timed: d.restType === 'EVENT',
      caseId: c?.id ?? '',
      caseFileNumber: c?.fileNumber ?? '',
      caseName: c?.name ?? '',
      color: d.calendarColor,
      calendarName: '',
      calendarId: d.calendarId,
      documents: d.documents,
    };
  }

  /** Saves the calendar entry (create or update), then closes and reloads. */
  protected onSaveEvent(draft: EventDraft): void {
    this.calendar.save(draft).subscribe({
      next: () => { this.eventEditor.set(null); this.reloadDetail(); },
      error: () => undefined,
    });
  }

  /** Deletes the entry from the editor's delete button, then closes and reloads. */
  protected onDeleteEvent(id: string): void {
    const caseId = this.selectedId();
    this.calendar.remove(id).subscribe({
      next: () => { this.eventEditor.set(null); if (this.selectedId() === caseId) { this.reloadDetail(); } },
      error: () => undefined,
    });
  }

  /** Confirms, then deletes a due date / calendar entry and reloads. */
  protected confirmDeleteDue(d: DueDate): void {
    if (this.dueDeleting()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.due.deleteConfirm', { name: d.reason || '' }))) {
      return;
    }
    const id = this.selectedId();
    this.dueDeleting.set(d.id);
    this.calendar.remove(d.id).subscribe({
      next: () => { this.dueDeleting.set(null); if (this.selectedId() === id) { this.reloadDetail(); } },
      error: () => this.dueDeleting.set(null),
    });
  }

  // ----- Berechtigungen (authorized groups) -----

  /** Groups not yet authorized on the case (for the add dropdown). */
  protected availableGroups(): CaseGroup[] {
    const current = new Set((this.caseGroups() ?? []).map((g) => g.id));
    return this.allGroups().filter((g) => !current.has(g.id));
  }

  /** Adds an authorized group (PUT the full new set), then refreshes the list. */
  protected addAllowedGroup(groupId: string): void {
    const g = this.allGroups().find((x) => x.id === groupId);
    const id = this.selectedId();
    if (!g || !id) {
      return;
    }
    const next = [...(this.caseGroups() ?? []), g];
    this.cases.setAllowedGroups(id, next).subscribe({
      next: () => { if (this.selectedId() === id) { this.caseGroups.set(next); } },
      error: () => undefined,
    });
  }

  /** Removes an authorized group (PUT the reduced set), then refreshes the list. */
  protected removeAllowedGroup(g: CaseGroup): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    const next = (this.caseGroups() ?? []).filter((x) => x.id !== g.id);
    this.cases.setAllowedGroups(id, next).subscribe({
      next: () => { if (this.selectedId() === id) { this.caseGroups.set(next); } },
      error: () => undefined,
    });
  }

  // ----- Etiketten (case tags) -----

  /** Plain single-value labels on the case in display order (excludes list tags, which get dropdowns). */
  protected singleTags(): CaseTag[] {
    const defs = this.tagDefs();
    return defs.sorted((this.caseTags() ?? []).filter((t) => !defs.isListTag(t.name)));
  }

  /** Single-value labels not yet applied (for the add dropdown), in display order. */
  protected availableTags(): string[] {
    const current = new Set((this.caseTags() ?? []).map((t) => t.name));
    return this.tagDefs().simpleNames.filter((t) => !current.has(t));
  }

  /** The labels of a document in display order, for its row. */
  protected docTags(doc: CaseDocument): { name: string; value: string }[] {
    return this.docTagDefs().sorted(doc.tags.map((name) => ({ name, value: doc.tagValues[name] ?? '' })));
  }

  /** The currently selected value of a list tag on this case ('' when unset). */
  protected multiTagValue(def: TagDefinition): string {
    return (this.caseTags() ?? []).find((t) => t.name === def.name)?.value ?? '';
  }

  /**
   * Sets (or clears) a list tag's value: a value updates/creates it (setTag by name), an empty
   * choice removes the existing tag. The local tag list is updated optimistically first so the
   * dropdown keeps the chosen value (otherwise change detection would snap it back before the
   * server round-trip), then reconciled with the server's tags on completion.
   */
  protected setMultiTag(def: TagDefinition, value: string): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    const existing = (this.caseTags() ?? []).find((t) => t.name === def.name);
    // Optimistic local update: drop any current tag of this name, then add the chosen value.
    this.caseTags.update((tags) => {
      const rest = (tags ?? []).filter((t) => t.name !== def.name);
      return value ? [...rest, { id: existing?.id ?? 'pending', name: def.name, value }] : rest;
    });
    const reconcile = () => this.reloadTags(id);
    if (value) {
      this.cases.addTag(id, def.name, value).subscribe({ next: reconcile, error: reconcile });
    } else if (existing) {
      this.cases.removeTag(existing.id).subscribe({ next: reconcile, error: reconcile });
    }
  }

  /** Adds a label/tag to the case, then reloads the tag list. */
  protected addTag(name: string): void {
    const id = this.selectedId();
    if (!name || !id) {
      return;
    }
    this.cases.addTag(id, name).subscribe({
      next: () => this.reloadTags(id),
      error: () => undefined,
    });
  }

  /** Removes a label/tag from the case, then reloads the tag list. */
  protected removeTag(t: CaseTag): void {
    const id = this.selectedId();
    this.cases.removeTag(t.id).subscribe({
      next: () => { if (id) { this.reloadTags(id); } },
      error: () => undefined,
    });
  }

  private reloadTags(id: string): void {
    this.cases.tags(id).subscribe((t) => { if (this.selectedId() === id) { this.caseTags.set(t); } });
  }

  // ----- Verknüpfte Akten (case links) -----

  /**
   * Opens a linked case via the /cases/:id deep link — the same navigation the list rows use, so
   * the link can be followed in both directions (the other case shows the link back).
   */
  protected openLinkedCase(l: CaseLink): void {
    this.open(l.linkedCaseId);
  }

  /** Opens the dialog for a new link (case picker + optional description). */
  protected openAddLink(): void {
    this.linkTerm.set('');
    this.linkResults.set([]);
    this.linkTarget.set(null);
    this.linkDescription.set('');
    this.linkError.set(null);
    this.linkDialog.set({ link: null });
  }

  /** Opens the dialog to edit an existing link's description. */
  protected openEditLink(l: CaseLink): void {
    this.linkTerm.set('');
    this.linkResults.set([]);
    this.linkTarget.set(null);
    this.linkDescription.set(l.description);
    this.linkError.set(null);
    this.linkDialog.set({ link: l });
  }

  protected closeLinkDialog(): void {
    this.linkDialog.set(null);
  }

  protected onLinkSearch(term: string): void {
    this.linkTerm.set(term);
    this.linkSearch$.next(term);
  }

  protected pickLinkTarget(c: CaseOverview): void {
    this.linkTarget.set(c);
    this.linkError.set(null);
  }

  /**
   * Creates the link (add mode) or writes the changed description (edit mode). A self-link is
   * refused locally; every other rejection (e.g. an already linked pair) is shown with the
   * server's own message.
   */
  protected saveLink(): void {
    const id = this.selectedId();
    const dlg = this.linkDialog();
    if (!id || !dlg || this.linkSaving()) {
      return;
    }
    const description = this.linkDescription().trim();
    const done = () => { this.linkSaving.set(false); this.closeLinkDialog(); this.reloadLinks(id); };
    const failed = (e: HttpErrorResponse) => { this.linkSaving.set(false); this.linkError.set(this.linkErrorMsg(e)); };
    if (dlg.link) {
      this.linkSaving.set(true);
      this.cases.updateCaseLink(id, dlg.link.id, description).subscribe({ next: done, error: failed });
      return;
    }
    const target = this.linkTarget();
    if (!target) {
      return;
    }
    if (target.id === id) {
      this.linkError.set(this.transloco.translate('akten.links.selfError'));
      return;
    }
    this.linkSaving.set(true);
    this.cases.createCaseLink(id, target.id, description).subscribe({ next: done, error: failed });
  }

  /** Removes a link after a confirmation, then refreshes the card. */
  protected confirmRemoveLink(l: CaseLink): void {
    const id = this.selectedId();
    if (!id || this.linkRemoving()) {
      return;
    }
    const name = [l.linkedCaseFileNumber, l.linkedCaseName].filter(Boolean).join(' ');
    if (!confirm(this.transloco.translate('akten.links.removeConfirm', { name }))) {
      return;
    }
    this.linkRemoving.set(l.id);
    this.cases.deleteCaseLink(id, l.id).subscribe({
      next: () => { this.linkRemoving.set(null); this.reloadLinks(id); },
      error: () => this.linkRemoving.set(null),
    });
  }

  private reloadLinks(id: string): void {
    this.cases.caseLinks(id).subscribe((l) => { if (this.selectedId() === id) { this.caseLinks.set(l); } });
  }

  /**
   * The server's message for a rejected link write, shown to the user instead of being swallowed.
   * The v8 error envelope is {status, error, message} with the message prefixed by the exception
   * type, which is dropped for display; falls back to a generic text.
   */
  private linkErrorMsg(e: HttpErrorResponse): string {
    const body = e?.error;
    let raw = '';
    if (body && typeof body === 'object' && typeof body.message === 'string') {
      raw = body.message;
    } else if (typeof body === 'string') {
      raw = body;
    }
    const msg = raw.replace(/^\w*(?:Exception|Error):\s*/, '').trim();
    return msg || this.transloco.translate('akten.links.writeError');
  }

  // ----- Instant-Nachrichten (compose) -----

  /** Posts the composed message to the case, then clears the box and reloads the thread. */
  protected sendMessage(): void {
    const id = this.selectedId();
    const content = this.messageDraft().trim();
    const sender = this.currentUser();
    if (!id || !content || !sender) {
      return;
    }
    this.cases.sendMessage(id, sender, content).subscribe({
      next: () => {
        this.messageDraft.set('');
        this.cases.messages(id).subscribe((m) => { if (this.selectedId() === id) { this.caseMessages.set(m); } });
      },
      error: () => undefined,
    });
  }

  /** Case messages newest-first for the chat view (the service already returns newest-first). */
  protected chatMessages(): CaseMessage[] {
    return this.caseMessages() ?? [];
  }

  /** Switches the active detail tab and lazily loads its data on first open. */
  protected selectTab(tab: CaseTab): void {
    this.activeTab.set(tab);
    if (tab === 'history' && this.history() === null && !this.historyLoading()) {
      this.loadHistory();
    } else if (tab === 'finance' && this.invoices() === null && !this.financeLoading()) {
      this.loadFinance();
    } else if (tab === 'zeiten' && this.timesheets() === null && !this.timesheetsLoading()) {
      this.loadTimesheets();
    } else if (tab === 'parties' && this.partyRelations() === null) {
      this.loadPartyRelations();
    }
  }

  /** Reads the relationships among the case's parties — one request for all of them. */
  private loadPartyRelations(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.partyRelations(id).subscribe((rows) => {
      if (this.selectedId() === id) {
        this.partyRelations.set(rows);
      }
    });
  }

  /** After a party was added or removed: relationships among the parties may have changed. */
  private reloadPartyRelations(): void {
    this.partyRelations.set(null);
    if (this.activeTab() === 'parties') {
      this.loadPartyRelations();
    }
  }

  /** Scrolls to the (first) entry of the given party and highlights it briefly. */
  protected jumpToParty(addressId: string): void {
    const target = (this.selected()?.parties ?? []).find((p) => p.addressId === addressId);
    if (!target) {
      return;
    }
    document.getElementById('party-' + target.id)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    this.flashParty.set(addressId);
    setTimeout(() => { if (this.flashParty() === addressId) { this.flashParty.set(null); } }, 1500);
  }

  protected loadHistory(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.historyLoading.set(true);
    this.historyError.set(false);
    this.cases.history(id).subscribe({
      next: (rows) => {
        if (this.selectedId() !== id) {
          return;
        }
        this.history.set(rows);
        this.historyLoading.set(false);
      },
      error: () => {
        if (this.selectedId() !== id) {
          return;
        }
        this.historyError.set(true);
        this.historyLoading.set(false);
      },
    });
  }

  private loadFinance(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.financeLoading.set(true);
    this.financeError.set(false);
    forkJoin({
      invoices: this.cases.invoices(id),
      payments: this.cases.payments(id),
      accountEntries: this.cases.accountEntries(id),
    }).subscribe({
      next: ({ invoices, payments, accountEntries }) => {
        if (this.selectedId() !== id) {
          return;
        }
        this.invoices.set(invoices);
        this.payments.set(payments);
        this.accountEntries.set(accountEntries);
        this.financeLoading.set(false);
      },
      error: () => {
        if (this.selectedId() !== id) {
          return;
        }
        this.financeError.set(true);
        this.financeLoading.set(false);
      },
    });
  }

  /**
   * Loads the case's (open) timesheets, then their positions in parallel. Mirrors the desktop
   * "Zeiten" tab: a list of timesheet projects, each with its time entries. Read-only.
   */
  private loadTimesheets(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.timesheetsLoading.set(true);
    this.timesheetsError.set(false);
    this.cases.timesheets(id).subscribe({
      next: (sheets) => {
        if (this.selectedId() !== id) {
          return;
        }
        if (!sheets.length) {
          this.timesheets.set([]);
          this.timesheetsLoading.set(false);
          return;
        }
        forkJoin(
          sheets.map((s) => this.cases.timesheetPositions(s.id).pipe(
            map((positions) => ({ ...s, positions })),
          )),
        ).subscribe({
          next: (views) => {
            if (this.selectedId() !== id) {
              return;
            }
            this.timesheets.set(views);
            this.timesheetsLoading.set(false);
          },
          error: () => {
            if (this.selectedId() !== id) {
              return;
            }
            this.timesheetsError.set(true);
            this.timesheetsLoading.set(false);
          },
        });
      },
      error: () => {
        if (this.selectedId() !== id) {
          return;
        }
        this.timesheetsError.set(true);
        this.timesheetsLoading.set(false);
      },
    });
  }

  /** Retries the currently-active tab's lazy load (history/finance/zeiten). */
  protected retryTab(): void {
    if (this.activeTab() === 'history') {
      this.loadHistory();
    } else if (this.activeTab() === 'finance') {
      this.loadFinance();
    } else if (this.activeTab() === 'zeiten') {
      this.loadTimesheets();
    }
  }

  /** Timesheets matching the active status filter (status 20 = closed). */
  protected visibleTimesheets(): TimesheetView[] {
    const all = this.timesheets() ?? [];
    const f = this.zeitenFilter();
    if (f === 'open') {
      return all.filter((t) => t.status !== 20);
    }
    if (f === 'closed') {
      return all.filter((t) => t.status === 20);
    }
    return all;
  }

  /** Count of timesheets for a given filter (shown as a badge on the filter buttons). */
  protected zeitenCount(f: ZeitenFilter): number {
    const all = this.timesheets() ?? [];
    if (f === 'open') {
      return all.filter((t) => t.status !== 20).length;
    }
    if (f === 'closed') {
      return all.filter((t) => t.status === 20).length;
    }
    return all.length;
  }

  /** Net sum of a timesheet's positions. */
  protected tsNet(positions: TimesheetPosition[]): number {
    return sumNet(positions);
  }

  /** Sum of the still-unbilled (no invoice) positions — the invoiceable amount. */
  protected tsInvoiceable(positions: TimesheetPosition[]): number {
    return sumInvoiceable(positions);
  }

  /** Total tracked duration of a timesheet's completed positions, formatted "h:mm". */
  protected tsDuration(positions: TimesheetPosition[]): string {
    return sumDuration(positions);
  }

  /** The running positions of a timesheet (shown directly in the tab). */
  protected runningPositions(positions: TimesheetPosition[]): TimesheetPosition[] {
    return positions.filter((p) => p.running);
  }

  /** A single position's duration, formatted "h:mm" (empty while running or unstarted). */
  protected durationOf(p: TimesheetPosition): string {
    const ms = positionMillis(p);
    return ms > 0 ? formatDurationMs(ms) : '—';
  }

  // ----- Zeiten: editing (projects, entries, stopwatch) -----

  /** True when any loaded timesheet has a running (live) timer. */
  protected hasRunningPosition(): boolean {
    return (this.timesheets() ?? []).some((t) => t.positions.some((p) => p.running));
  }

  /** Live elapsed time of a running position ("h:mm:ss"), recomputed each nowTick. */
  protected runningElapsed(p: TimesheetPosition): string {
    return elapsedOf(p, this.nowTick());
  }

  /** Opens the project editor to create a new timesheet on this case. */
  protected openNewTimesheet(): void {
    this.editingTimesheet.set({ sheet: null });
  }

  /** Opens the project editor to edit an existing timesheet. */
  protected openEditTimesheet(ts: TimesheetView): void {
    this.editingTimesheet.set({ sheet: ts });
  }

  /** Persists the project (create/update) + its allowed positions, then closes and reloads. */
  protected onSaveTimesheet(result: TimesheetSaveResult): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.saveTimesheetWithTemplates(id, result.data, result.templates).subscribe({
      next: () => { this.editingTimesheet.set(null); this.reloadTimesheets(); },
      error: () => undefined,
    });
  }

  /** Confirms, then deletes a timesheet (project) including its entries and reloads. */
  protected confirmDeleteTimesheet(ts: TimesheetView): void {
    if (this.timesheetDeleting()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.zeiten.deleteConfirm', { name: ts.name || '' }))) {
      return;
    }
    this.timesheetDeleting.set(ts.id);
    this.cases.deleteTimesheet(ts.id).subscribe({
      next: () => { this.timesheetDeleting.set(null); this.reloadTimesheets(); },
      error: () => this.timesheetDeleting.set(null),
    });
  }

  /** Opens the entry editor to start a stopwatch on a timesheet. */
  protected openStartPosition(ts: TimesheetView): void {
    this.positionError.set('');
    this.positionEditor.set({ mode: 'start', timesheetId: ts.id, position: null });
  }

  /** Opens the entry editor to add a manual entry (explicit start/stop) to a timesheet. */
  protected openManualPosition(ts: TimesheetView): void {
    this.positionError.set('');
    this.positionEditor.set({ mode: 'manual', timesheetId: ts.id, position: null });
  }

  /** Opens the entry editor to edit an existing entry. */
  protected openEditPosition(ts: TimesheetView, p: TimesheetPosition): void {
    this.positionError.set('');
    this.positionEditor.set({ mode: 'edit', timesheetId: ts.id, position: p });
  }

  /** Persists an entry from the editor (start / add / update), then closes and reloads. */
  protected onSavePosition(r: PositionEditResult): void {
    const ctx = this.positionEditor();
    if (!ctx) {
      return;
    }
    const base: PositionWrite = {
      name: r.name,
      description: r.description,
      unitPrice: r.unitPrice,
      taxRate: r.taxRate,
      principal: r.principal,
    };
    let call: Observable<unknown>;
    if (r.mode === 'start') {
      call = defer(() => this.ownTimer(r.principal) ? this.tracking.offerToStopRunning(this.selectedId() ?? '') : of(undefined)).pipe(
        switchMap(() => this.cases.startPosition(ctx.timesheetId, base)));
    } else {
      const withTimes: PositionWrite = {
        ...base,
        started: toServerDateTime(r.startLocal),
        stopped: toServerDateTime(r.stopLocal),
      };
      call = r.mode === 'edit' && r.positionId
        ? this.cases.updatePosition(ctx.timesheetId, r.positionId, withTimes)
        : this.cases.addPosition(ctx.timesheetId, withTimes);
    }
    this.positionSaving.set(true);
    this.positionError.set('');
    call.pipe(finalize(() => this.positionSaving.set(false))).subscribe({
      next: () => { this.positionEditor.set(null); this.reloadTimesheets(); },
      error: (e: unknown) => {
        this.positionError.set(`${this.transloco.translate('akten.zeiten.saveError')} ${serverMessage(e)}`.trim());
        this.reloadTimesheets(); // other timers may have been stopped already
      },
    });
  }

  /** Whether a timer is started for the current user; only their own timers can run in parallel to it. */
  private ownTimer(principal: string): boolean {
    return principal === this.auth.user()?.username;
  }

  /** After a timer was started or stopped in the case header: updates the time tab if it is loaded. */
  protected onQuickTracking(refreshTracking = false): void {
    if (this.timesheets() !== null) {
      this.loadTimesheets();
    }
    if (refreshTracking) {
      this.tracking.refresh();
    }
  }

  /** Stops a running timer (server timestamps the stop), then reloads. */
  protected stopRunning(ts: TimesheetView, p: TimesheetPosition): void {
    if (this.positionBusy()) {
      return;
    }
    this.positionBusy.set(p.id);
    this.cases.stopPosition(ts.id, p.id, {
      name: p.name, description: p.description, unitPrice: p.unitPrice, taxRate: p.taxRate, principal: p.principal,
    }).subscribe({
      next: () => { this.positionBusy.set(null); this.reloadTimesheets(); },
      error: () => this.positionBusy.set(null),
    });
  }

  /** Confirms, then deletes a time entry and reloads. */
  protected confirmDeletePosition(ts: TimesheetView, p: TimesheetPosition): void {
    if (this.positionBusy()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.zeiten.pos.deleteConfirm', { name: p.name || p.description || '' }))) {
      return;
    }
    this.positionBusy.set(p.id);
    this.cases.deletePosition(ts.id, p.id).subscribe({
      next: () => { this.positionBusy.set(null); this.reloadTimesheets(); },
      error: () => this.positionBusy.set(null),
    });
  }

  /** Reloads the current case's timesheets + positions after a write (keeps the tab open + detail dialog). */
  protected reloadTimesheets(): void {
    this.loadTimesheets();
    // The header stopwatch indicator may have changed (a timer started/stopped/was deleted).
    this.tracking.refresh();
  }

  /** The timesheet whose full entry list is shown in the detail dialog (null when closed). */
  protected detailTimesheet(): TimesheetView | null {
    const id = this.detailTimesheetId();
    return id ? (this.timesheets() ?? []).find((t) => t.id === id) ?? null : null;
  }

  /** Opens the full-entry detail dialog for a project. */
  protected openDetail(ts: TimesheetView): void {
    this.detailTimesheetId.set(ts.id);
  }

  /** Sum of an invoice list's gross totals (for the finance summary). */
  protected sumGross(list: CaseInvoice[] | null): number {
    return (list ?? []).reduce((acc, i) => acc + (i.totalGross || 0), 0);
  }

  /** Sum of a payment list's totals (for the finance summary). */
  protected sumPayments(list: CasePayment[] | null): number {
    return (list ?? []).reduce((acc, p) => acc + (p.total || 0), 0);
  }

  /** Item count shown as a badge on a finance sub-nav button. */
  protected financeCount(view: FinanceView): number {
    const list = view === 'invoices' ? this.invoices()
      : view === 'payments' ? this.payments()
        : this.accountEntries();
    return list?.length ?? 0;
  }

  /**
   * Per-category account totals (mirrors ArchiveFilePanel.updateAccountTotals): for each of
   * the three categories — earnings/spendings, escrow, expenditures — the sum of credits
   * (`in`), the sum of debits (`out`) and the net (`in - out`). Returned in display order.
   */
  protected accountSummary(): { key: 'earnings' | 'escrow' | 'expenditures'; in: number; out: number; net: number }[] {
    const list = this.accountEntries() ?? [];
    const s = (pick: (e: AccountEntry) => number) => list.reduce((acc, e) => acc + (pick(e) || 0), 0);
    const earningsIn = s((e) => e.earnings);
    const earningsOut = s((e) => e.spendings);
    const escrowIn = s((e) => e.escrowIn);
    const escrowOut = s((e) => e.escrowOut);
    const expIn = s((e) => e.expendituresIn);
    const expOut = s((e) => e.expendituresOut);
    return [
      { key: 'earnings', in: earningsIn, out: earningsOut, net: earningsIn - earningsOut },
      { key: 'escrow', in: escrowIn, out: escrowOut, net: escrowIn - escrowOut },
      { key: 'expenditures', in: expIn, out: expOut, net: expIn - expOut },
    ];
  }

  // ----- Aktenkonto (account entries: create / edit / duplicate / delete) -----

  /** Contact options for the entry editor ("von/an"): the case's parties that link an address. */
  protected accountContacts(): ContactOption[] {
    const seen = new Set<string>();
    const out: ContactOption[] = [];
    for (const p of this.selected()?.parties ?? []) {
      if (p.addressId && !seen.has(p.addressId)) {
        seen.add(p.addressId);
        out.push({ id: p.addressId, name: p.contact || p.contactName || p.involvementType || p.addressId });
      }
    }
    return out;
  }

  /** Invoice options for the entry editor ("Beleg"): the case's invoices. */
  protected accountInvoiceOptions(): InvoiceOption[] {
    return (this.invoices() ?? []).map((i) => ({ id: i.id, label: i.invoiceNumber || i.name || i.id }));
  }

  /** Opens the account-entry editor to create a new "Buchung". */
  protected openNewAccountEntry(): void {
    this.editingAccountEntry.set({ entry: null });
  }

  /** Opens the account-entry editor to edit an entry. */
  protected openEditAccountEntry(e: AccountEntry): void {
    this.editingAccountEntry.set({ entry: e });
  }

  /** Opens the editor pre-filled from an entry as a new one (id dropped, dated today). */
  protected duplicateAccountEntry(e: AccountEntry): void {
    this.editingAccountEntry.set({ entry: { ...e, id: '', date: new Date().toISOString() } });
  }

  /** Persists the entry (create when it has no id, else update), then closes and reloads. */
  protected onSaveAccountEntry(data: AccountEntryWrite): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    const call = data.id
      ? this.cases.updateAccountEntry(data.id, data)
      : this.cases.createAccountEntry(id, data);
    call.subscribe({
      next: () => { this.editingAccountEntry.set(null); this.reloadAccountEntries(); },
      error: () => undefined,
    });
  }

  /** Confirms, then deletes an account entry and reloads. */
  protected confirmDeleteAccountEntry(e: AccountEntry): void {
    if (this.accountDeleting()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.acct.deleteConfirm'))) {
      return;
    }
    this.accountDeleting.set(e.id);
    this.cases.deleteAccountEntry(e.id).subscribe({
      next: () => { this.accountDeleting.set(null); this.reloadAccountEntries(); },
      error: () => this.accountDeleting.set(null),
    });
  }

  /** Re-fetches the case account entries after a write (keeps the finance tab open). */
  private reloadAccountEntries(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.accountEntries(id).subscribe((rows) => {
      if (this.selectedId() === id) {
        this.accountEntries.set(rows);
      }
    });
  }

  // ----- Rechnungen / Belege (invoices: create / edit / positions / duplicate / mark-paid / delete) -----

  /** Opens the invoice editor to create a new invoice. */
  protected openNewInvoice(): void {
    this.editingInvoice.set({ entry: null });
  }

  /** Opens the invoice editor to edit an invoice's master data. */
  protected openEditInvoice(inv: CaseInvoice): void {
    this.editingInvoice.set({ entry: inv });
  }

  /** Opens the line-item (positions) dialog for an invoice. */
  protected openInvoicePositions(inv: CaseInvoice): void {
    this.invoicePositionsFor.set({ id: inv.id, label: inv.invoiceNumber || inv.name || '' });
  }

  /** Persists the invoice (create/update), then closes and reloads. */
  protected onSaveInvoice(data: InvoiceWrite): void {
    const call = data.id ? this.cases.updateInvoice(data.id, data) : this.cases.createInvoice(data);
    call.subscribe({
      next: () => { this.editingInvoice.set(null); this.reloadInvoices(); },
      error: () => undefined,
    });
  }

  /** Duplicates an invoice within this case, then reloads. */
  protected duplicateInvoiceEntry(inv: CaseInvoice): void {
    const id = this.selectedId();
    if (!id || this.invoiceBusy()) {
      return;
    }
    this.invoiceBusy.set(inv.id);
    this.cases.duplicateInvoice(inv.id, id, inv.lastPoolId).subscribe({
      next: () => { this.invoiceBusy.set(null); this.reloadInvoices(); },
      error: () => this.invoiceBusy.set(null),
    });
  }

  /** Marks an invoice as paid ("bezahlt") via an update, then reloads. */
  protected markInvoicePaid(inv: CaseInvoice): void {
    const id = this.selectedId();
    if (!id || this.invoiceBusy()) {
      return;
    }
    this.invoiceBusy.set(inv.id);
    this.cases.updateInvoice(inv.id, this.toInvoiceWrite(inv, id, 'bezahlt')).subscribe({
      next: () => { this.invoiceBusy.set(null); this.reloadInvoices(); },
      error: () => this.invoiceBusy.set(null),
    });
  }

  /** Confirms, then deletes an invoice and reloads. */
  protected confirmDeleteInvoice(inv: CaseInvoice): void {
    if (this.invoiceBusy()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.inv.deleteConfirm', { name: inv.invoiceNumber || inv.name || '' }))) {
      return;
    }
    this.invoiceBusy.set(inv.id);
    this.cases.deleteInvoice(inv.id).subscribe({
      next: () => { this.invoiceBusy.set(null); this.reloadInvoices(); },
      error: () => this.invoiceBusy.set(null),
    });
  }

  /** Builds an InvoiceWrite from a loaded invoice, optionally overriding the status (mark-paid). */
  private toInvoiceWrite(inv: CaseInvoice, caseId: string, status?: string): InvoiceWrite {
    return {
      id: inv.id,
      caseId,
      name: inv.name,
      description: inv.description,
      invoiceType: inv.invoiceTypeId,
      lastPoolId: inv.lastPoolId,
      contactId: inv.contactId || undefined,
      sender: inv.sender || undefined,
      status: status ?? inv.status,
      paymentType: inv.paymentType || 'BANKTRANSFER',
      smallBusiness: inv.smallBusiness,
      currency: inv.currency || 'EUR',
      creationDate: inv.creationDate || undefined,
      dueDate: inv.dueDate || undefined,
      periodFrom: inv.periodFrom || undefined,
      periodTo: inv.periodTo || undefined,
      total: inv.total,
      totalGross: inv.totalGross,
    };
  }

  /** Re-fetches the case's invoices after a write (totals/status may have changed). */
  protected reloadInvoices(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.invoices(id).subscribe((rows) => {
      if (this.selectedId() === id) {
        this.invoices.set(rows);
      }
    });
  }

  // ----- Zahlungen (payments) -----

  /** Opens the payment editor to create a new payment. */
  protected openNewPayment(): void {
    this.editingPayment.set({ entry: null });
  }

  /** Opens the payment editor to edit a payment. */
  protected openEditPayment(pay: CasePayment): void {
    this.editingPayment.set({ entry: pay });
  }

  /** Persists the payment (create/update), then closes and reloads. */
  protected onSavePayment(data: PaymentWrite): void {
    const call = data.id ? this.cases.updatePayment(data.id, data) : this.cases.createPayment(data);
    call.subscribe({
      next: () => { this.editingPayment.set(null); this.reloadPayments(); },
      error: () => undefined,
    });
  }

  /** Confirms, then deletes a payment and reloads. */
  protected confirmDeletePayment(pay: CasePayment): void {
    const caseId = this.selectedId();
    if (!caseId || this.paymentBusy()) {
      return;
    }
    if (!confirm(this.transloco.translate('akten.pay.deleteConfirm', { name: pay.paymentNumber || pay.name || '' }))) {
      return;
    }
    this.paymentBusy.set(pay.id);
    this.cases.deletePayment(caseId, pay.id).subscribe({
      next: () => { this.paymentBusy.set(null); this.reloadPayments(); },
      error: () => this.paymentBusy.set(null),
    });
  }

  /** Re-fetches the case's payments after a write. */
  protected reloadPayments(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.cases.payments(id).subscribe((rows) => {
      if (this.selectedId() === id) {
        this.payments.set(rows);
      }
    });
  }

  /** Mobile "back" from the detail: return to the plain list URL. */
  protected clearSelection(): void {
    this.router.navigate(['/cases']);
  }

  /** Toggles the current case as a pinned shortcut in the header pin bar. */
  protected togglePin(c: CaseDetail): void {
    this.pins.toggle({ kind: 'case', id: c.id, label: c.fileNumber, title: c.name });
  }

  protected initials(name: string): string {
    return name
      .split(/\s+/)
      .filter(Boolean)
      .map((w) => w[0])
      .slice(0, 2)
      .join('')
      .toUpperCase();
  }

  /**
   * Readable foreground (black or white) for a given "#rrggbb" background, chosen by the
   * background's perceived luminance so the party-type colour never renders unreadable initials.
   */
  protected contrastOn(hex: string): string {
    const m = /^#?([0-9a-f]{6})$/i.exec(hex);
    if (!m) { return '#fff'; }
    const n = parseInt(m[1], 16);
    const r = (n >> 16) & 0xff, g = (n >> 8) & 0xff, b = n & 0xff;
    // Rec. 601 luma; > 150 counts as a light background → dark text.
    return 0.299 * r + 0.587 * g + 0.114 * b > 150 ? '#16232e' : '#fff';
  }

  /**
   * Deadlines/follow-ups for the overview: only open (not done) ones with a date — overdue and
   * upcoming — soonest first, capped at 10. Overdue entries naturally sort to the top.
   */
  protected overviewDueDates(): DueDate[] {
    return (this.selected()?.dueDates ?? [])
      .filter((d) => !d.done && d.dueDate)
      .sort((a, b) => (a.dueDate < b.dueDate ? -1 : a.dueDate > b.dueDate ? 1 : 0))
      .slice(0, 10);
  }

  /** Recent documents for the overview: most recent first, capped at 20. */
  protected overviewDocuments(): CaseDocument[] {
    return [...(this.selected()?.documents ?? [])]
      .sort((a, b) => (a.date < b.date ? 1 : a.date > b.date ? -1 : 0))
      .slice(0, 20);
  }

  /** True when a deadline is open and its date is today or in the past. */
  protected isOverdue(d: DueDate): boolean {
    if (!d.dueDate) {
      return false;
    }
    const end = new Date();
    end.setHours(23, 59, 59, 999);
    return new Date(d.dueDate) <= end;
  }
}

/** ---- (timesheet helpers moved to ./timesheet.util) ---- */


/** Every folder id of a case (root + descendants); ['' ] when the case has no folder tree. */
function collectFolderIds(detail: CaseDetail | null): string[] {
  if (!detail?.rootFolder) { return ['']; }
  const ids: string[] = [];
  const walk = (f: DocFolder) => { ids.push(f.id); f.children.forEach(walk); };
  walk(detail.rootFolder);
  return ids;
}

/**
 * Compares two documents by the given sort criterion in ascending order (the caller applies the
 * direction and a name tiebreaker). Favourites sort ascending = favourites first. The 'folder'
 * criterion is handled by the caller (it needs the folder-path map), so it falls through to 0.
 */
function comparePrimary(a: CaseDocument, b: CaseDocument, key: DocSortKey, mode: 'change' | 'creation'): number {
  switch (key) {
    case 'name':
      return docDisplayTitle(a).localeCompare(docDisplayTitle(b), undefined, { sensitivity: 'base' });
    case 'received': {
      // Documents without a received date sort after dated ones (ascending).
      if (!a.receivedDate || !b.receivedDate) { return a.receivedDate ? -1 : b.receivedDate ? 1 : 0; }
      return a.receivedDate < b.receivedDate ? -1 : a.receivedDate > b.receivedDate ? 1 : 0;
    }
    case 'date': {
      const av = mode === 'change' ? a.changeDate : a.date;
      const bv = mode === 'change' ? b.changeDate : b.date;
      return av < bv ? -1 : av > bv ? 1 : 0;
    }
    case 'size':
      return a.sizeBytes - b.sizeBytes;
    case 'type':
      return a.ext.localeCompare(b.ext, undefined, { sensitivity: 'base' });
    case 'favorite':
      return a.favorite === b.favorite ? 0 : a.favorite ? -1 : 1;
    default:
      return 0;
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

/** State of the "send from the case" composer (e-mail or beA). */
interface SendDialogState {
  kind: 'email' | 'bea';
  caseRef: CaseRef;
  folderId: string;
  docs: { id: string; name: string }[];
  mailboxes: Mailbox[];
  mailboxId: string;
  emailHints: RecipientSuggestion[];
  safeId: string;
  senderLabel: string;
  beaHints: { safeId: string; label: string }[];
}
