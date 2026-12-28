import {
  ChangeDetectionStrategy, Component, computed, inject, input, OnInit, output, signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { forkJoin, of, Subject } from 'rxjs';
import { catchError, debounceTime, map, switchMap } from 'rxjs/operators';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { BeaService } from './bea.service';
import { BeaComposeMode, BeaIdentity, BeaListItem, BeaMessage, BeaSendRequest } from './bea.models';
import { CasesService } from '../akten/cases.service';
import { CaseOverview } from '../akten/case.models';
import { SendFilingComponent } from '../akten/send-filing.component';
import { fileSentMessage } from '../akten/send-filing.util';
import { beaOrigin } from '../akten/document-origin.util';
import { CaseRef, EventDraft } from '../calendar/calendar.models';
import { CalendarService } from '../calendar/calendar.service';
import { EventEditorComponent } from '../calendar/event-editor.component';
import { DocumentContentService } from '../shared/document-content.service';

/** A recipient chosen for the message: a Safe-ID plus a readable label. */
interface Recipient { safeId: string; label: string; }
/** An attachment to send: name + Base64 content + size. */
interface OutAttachment { name: string; content: string; size: number; }

/**
 * Modal composer for writing and sending a beA message (new / reply / forward). One recipient per
 * message (beA sends to a single Safe-ID); the recipient is picked from a SAFE directory search or,
 * for a reply, prefilled from the original sender. Bodies are plain text. Sending goes through
 * {@link BeaService.sendMessage}; a forward carries the original's document attachments.
 */
@Component({
  selector: 'jl-bea-compose',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, SendFilingComponent, EventEditorComponent],
  template: `
    <div class="cmp-backdrop" (click)="tryClose()"></div>
    <div class="cmp-dialog" role="dialog" aria-modal="true">
      <header class="cmp-head">
        <h2>{{ titleKey() | transloco }}</h2>
        <button type="button" class="icon-btn" (click)="tryClose()" [attr.aria-label]="'beaCompose.close' | transloco">
          <jl-icon name="close" [size]="18" />
        </button>
      </header>

      <div class="cmp-body">
        <div class="cmp-row">
          <label>{{ 'beaCompose.from' | transloco }}</label>
          <span class="cmp-static"><jl-icon name="shield" [size]="13" /> {{ senderLabel() }}</span>
        </div>

        <!-- Case: filing target (and Aktenzeichen of the sender) -->
        <div class="cmp-row">
          <label>{{ 'beaCompose.case' | transloco }}</label>
          @if (fileCase(); as c) {
            <span class="cmp-chip">
              <jl-icon name="cases" [size]="12" />
              <span class="cmp-chip-label">{{ c.fileNumber }} {{ c.name }}</span>
              <button type="button" class="cmp-chip-x" [disabled]="sending() || done()" (click)="fileCase.set(null)"
                      [attr.aria-label]="'beaCompose.changeCase' | transloco">✕</button>
            </span>
          } @else {
            <div class="cmp-search">
              <input type="search" [value]="caseTerm()" (input)="onCaseSearch($event)" (blur)="caseResults.set([])"
                     [placeholder]="'beaCompose.casePlaceholder' | transloco" autocomplete="off" />
              @if (caseResults().length) {
                <ul class="cmp-results">
                  @for (r of caseResults(); track r.id) {
                    <li (mousedown)="$event.preventDefault()" (click)="pickCase(r)">
                      <span class="cmp-res-name">{{ r.fileNumber }} {{ r.name }}</span>
                    </li>
                  }
                </ul>
              }
            </div>
          }
        </div>
        @if (fileCase(); as c) {
          <div class="cmp-row">
            <label>{{ 'sendFiling.label' | transloco }}</label>
            <jl-send-filing [caseId]="c.id" [disabled]="sending() || done()"
                            [(file)]="fileToCase" [(folderId)]="fileFolderId" [(followUp)]="followUp" />
          </div>
        }

        <!-- Recipient -->
        <div class="cmp-row cmp-recip">
          <label>{{ 'beaCompose.to' | transloco }}</label>
          @if (recipient(); as r) {
            <span class="cmp-chip">
              <jl-icon name="shield" [size]="12" />
              <span class="cmp-chip-label">{{ r.label }}</span>
              <button type="button" class="cmp-chip-x" [disabled]="sending()" (click)="clearRecipient()"
                      [attr.aria-label]="'beaCompose.changeRecipient' | transloco">✕</button>
            </span>
          } @else {
            <div class="cmp-search">
              @if (recipientHints().length) {
                <ul class="cmp-results cmp-hints">
                  @for (h of recipientHints(); track h.safeId) {
                    <li (click)="pickRecipient({ safeId: h.safeId, displayName: h.label })">
                      <span class="cmp-res-name">{{ h.label }}</span>
                      <span class="cmp-res-id">{{ h.safeId }}</span>
                    </li>
                  }
                </ul>
              }
              <div class="cmp-search-fields">
                <input type="text" [value]="qName()" (input)="qName.set($any($event.target).value)"
                       (keydown.enter)="searchRecipients()" [placeholder]="'beaCompose.searchName' | transloco" />
                <input type="text" [value]="qCity()" (input)="qCity.set($any($event.target).value)"
                       (keydown.enter)="searchRecipients()" [placeholder]="'beaCompose.searchCity' | transloco" />
                <input type="text" [value]="qZip()" (input)="qZip.set($any($event.target).value)"
                       (keydown.enter)="searchRecipients()" [placeholder]="'beaCompose.searchZip' | transloco" />
                <button type="button" class="cmp-search-btn" [disabled]="searching() || !canSearch()"
                        (click)="searchRecipients()">
                  <jl-icon name="search" [size]="14" /> {{ 'beaCompose.search' | transloco }}
                </button>
              </div>
              @if (searching()) { <p class="muted">{{ 'beaCompose.searching' | transloco }}</p> }
              @else if (searched() && !results().length) { <p class="muted">{{ 'beaCompose.noResults' | transloco }}</p> }
              @if (results().length) {
                <ul class="cmp-results">
                  @for (id of results(); track id.safeId) {
                    <li (click)="pickRecipient(id)">
                      <span class="cmp-res-name">{{ id.displayName }}</span>
                      <span class="cmp-res-id">{{ id.safeId }}</span>
                    </li>
                  }
                </ul>
              }
            </div>
          }
        </div>

        <div class="cmp-row">
          <label>{{ 'beaCompose.subject' | transloco }}</label>
          <input type="text" [value]="subject()" (input)="subject.set($any($event.target).value)" autocomplete="off" />
        </div>

        <div class="cmp-row cmp-refs">
          <label>{{ 'beaCompose.references' | transloco }}</label>
          <input type="text" [value]="referenceNumber()" (input)="referenceNumber.set($any($event.target).value)"
                 [placeholder]="'beaCompose.refSender' | transloco" autocomplete="off" />
          <input type="text" [value]="referenceJustice()" (input)="referenceJustice.set($any($event.target).value)"
                 [placeholder]="'beaCompose.refCourt' | transloco" autocomplete="off" />
        </div>

        <div class="cmp-row">
          <label>{{ 'beaCompose.priority' | transloco }}</label>
          <select [value]="priorityCode()" (change)="priorityCode.set($any($event.target).value)">
            <option value="">—</option>
            @for (p of priorities(); track p.code) { <option [value]="p.code">{{ p.name }}</option> }
          </select>
        </div>

        <div class="cmp-row cmp-flags">
          <label class="cmp-check">
            <input type="checkbox" [checked]="eebRequested()" (change)="eebRequested.set($any($event.target).checked)" />
            {{ 'beaCompose.eeb' | transloco }}
          </label>
          <label class="cmp-check">
            <input type="checkbox" [checked]="confidential()" (change)="confidential.set($any($event.target).checked)" />
            {{ 'beaCompose.confidential' | transloco }}
          </label>
        </div>

        <textarea class="cmp-text" [value]="body()" (input)="body.set($any($event.target).value)"
                  [placeholder]="'beaCompose.bodyPlaceholder' | transloco"></textarea>

        @if (attachments().length || loadingAtt()) {
          <div class="cmp-atts">
            @if (loadingAtt()) { <span class="muted">{{ 'beaCompose.loadingAtt' | transloco }}</span> }
            @for (a of attachments(); track $index) {
              <span class="cmp-att">
                <jl-icon name="paperclip" [size]="13" />
                <span class="cmp-att-name">{{ a.name }}</span>
                <span class="cmp-att-size">{{ formatSize(a.size) }}</span>
                <button type="button" class="cmp-att-x" (click)="removeAttachment($index)" aria-label="remove">✕</button>
              </span>
            }
          </div>
        }

        @if (error()) { <p class="cmp-error">{{ error() }}</p> }
        @if (done() && filingError()) { <p class="cmp-error">{{ filingError() }}</p> }
      </div>

      <footer class="cmp-foot">
        @if (done()) {
          <span class="cmp-spacer"></span>
          <button type="button" class="btn-primary" (click)="sent.emit()">{{ 'beaCompose.close' | transloco }}</button>
        } @else {
        <label class="cmp-attach-btn" [class.disabled]="sending()">
          <jl-icon name="paperclip" [size]="15" />
          <span>{{ 'beaCompose.attach' | transloco }}</span>
          <input type="file" multiple hidden [disabled]="sending()" (change)="onFiles($event)" />
        </label>
        <span class="cmp-spacer"></span>
        <button type="button" class="btn-ghost" [disabled]="sending()" (click)="tryClose()">
          {{ 'beaCompose.cancel' | transloco }}
        </button>
        <button type="button" class="btn-ghost" [disabled]="sending() || !canSaveDraft()" (click)="saveDraft()">
          {{ (savingDraft() ? 'beaCompose.savingDraft' : 'beaCompose.saveDraft') | transloco }}
        </button>
        <button type="button" class="btn-primary" [disabled]="sending() || !canSend()" (click)="send()">
          <jl-icon name="send" [size]="15" />
          <span>{{ (sending() ? 'beaCompose.sending' : 'beaCompose.send') | transloco }}</span>
        </button>
        }
      </footer>
    </div>
    @if (followupOpen()) {
      <jl-event-editor [presetCase]="followupCase()" (save)="onFollowupSave($event)" (close)="onFollowupClosed()" />
    }
  `,
  styleUrl: './bea-compose.component.css',
})
export class BeaComposeComponent implements OnInit {
  private readonly api = inject(BeaService);
  private readonly transloco = inject(TranslocoService);
  private readonly cases = inject(CasesService);
  private readonly calendar = inject(CalendarService);
  private readonly docContent = inject(DocumentContentService);

  readonly senderSafeId = input.required<string>();
  readonly senderLabel = input.required<string>();
  readonly mode = input.required<BeaComposeMode>();
  readonly seed = input<BeaMessage | null>(null);
  /** Case to preselect (send from a case): the message is filed into it, its file number is the sender reference. */
  readonly presetCase = input<CaseRef | null>(null);
  /** Folder of {@link presetCase} the sent message is filed into ('' = root). */
  readonly presetFolderId = input('');
  /** Case documents to attach (loaded on open). */
  readonly presetDocuments = input<{ id: string; name: string }[]>([]);
  /** Safe-IDs offered as one-click recipients (e.g. the case's parties). */
  readonly recipientHints = input<{ safeId: string; label: string }[]>([]);

  readonly sent = output<void>();
  readonly draftSaved = output<void>();
  readonly closed = output<void>();

  protected readonly recipient = signal<Recipient | null>(null);
  protected readonly subject = signal('');
  protected readonly body = signal('');
  protected readonly referenceNumber = signal('');
  protected readonly referenceJustice = signal('');
  protected readonly priorityCode = signal('');
  protected readonly eebRequested = signal(false);
  protected readonly confidential = signal(false);
  protected readonly attachments = signal<OutAttachment[]>([]);
  protected readonly priorities = signal<BeaListItem[]>([]);

  protected readonly sending = signal(false);
  protected readonly savingDraft = signal(false);
  protected readonly loadingAtt = signal(false);
  protected readonly error = signal<string | null>(null);

  /** Filing into a case + follow-up after sending. */
  protected readonly fileCase = signal<CaseRef | null>(null);
  protected readonly caseTerm = signal('');
  protected readonly caseResults = signal<CaseOverview[]>([]);
  private readonly caseSearch$ = new Subject<string>();
  protected readonly fileToCase = signal(true);
  protected readonly fileFolderId = signal('');
  protected readonly followUp = signal(false);
  protected readonly done = signal(false);
  protected readonly filingError = signal<string | null>(null);
  protected readonly followupOpen = signal(false);

  /** The full preset case (lawyer/assistant for the default assignee) if still selected. */
  protected readonly followupCase = computed(() => {
    const c = this.fileCase();
    const p = this.presetCase();
    return p && c && p.id === c.id ? p : c;
  });

  constructor() {
    this.caseSearch$.pipe(
      debounceTime(220),
      switchMap((q) => q.length < 2 ? of([] as CaseOverview[]) : this.cases.searchCases(q, 10)),
      takeUntilDestroyed(),
    ).subscribe((rows) => this.caseResults.set(rows));
  }

  // recipient search
  protected readonly qName = signal('');
  protected readonly qCity = signal('');
  protected readonly qZip = signal('');
  protected readonly results = signal<BeaIdentity[]>([]);
  protected readonly searching = signal(false);
  protected readonly searched = signal(false);

  protected readonly titleKey = computed(() => {
    switch (this.mode()) {
      case 'reply': return 'beaCompose.titleReply';
      case 'forward': return 'beaCompose.titleForward';
      default: return 'beaCompose.titleNew';
    }
  });

  protected readonly canSearch = computed(() =>
    !!(this.qName().trim() || this.qCity().trim() || this.qZip().trim()));
  protected readonly canSend = computed(() => !!this.recipient() && !!this.subject().trim());
  /** A draft may be saved with just a subject or body — no recipient required. */
  protected readonly canSaveDraft = computed(() =>
    !this.sending() && !!(this.subject().trim() || this.body().trim() || this.recipient()));

  ngOnInit(): void {
    this.api.messagePriorities().subscribe((p) => this.priorities.set(p));
    const pc = this.presetCase();
    if (pc) {
      this.fileCase.set(pc);
      this.referenceNumber.set(pc.fileNumber);
    }
    this.fileFolderId.set(this.presetFolderId());
    this.loadPresetDocuments();

    const seed = this.seed();
    const mode = this.mode();
    if (!seed || mode === 'new') { return; }

    // Carry the case references over to the reply/forward.
    this.referenceNumber.set(seed.referenceNumber);
    this.referenceJustice.set(seed.referenceJustice);

    if (mode === 'reply') {
      if (seed.senderSafeId) {
        this.recipient.set({ safeId: seed.senderSafeId, label: seed.senderName || seed.senderSafeId });
      }
      this.subject.set(ensurePrefix('Re: ', seed.subject));
      this.body.set('\n\n' + quoteReply(seed, this.transloco));
    } else if (mode === 'forward') {
      this.subject.set(ensurePrefix('Fwd: ', seed.subject));
      this.body.set('\n\n' + quoteForward(seed, this.transloco));
      this.loadForwardedAttachments(seed);
    }
  }

  // ----- recipient search -----

  protected searchRecipients(): void {
    if (!this.canSearch() || this.searching()) { return; }
    this.searching.set(true);
    this.searched.set(true);
    this.api.searchIdentity({
      surName: this.qName().trim() || undefined,
      city: this.qCity().trim() || undefined,
      zipCode: this.qZip().trim() || undefined,
    }).subscribe({
      next: (rows) => { this.results.set(rows); this.searching.set(false); },
      error: () => { this.results.set([]); this.searching.set(false); },
    });
  }

  protected pickRecipient(id: Pick<BeaIdentity, 'safeId' | 'displayName'>): void {
    this.recipient.set({ safeId: id.safeId, label: id.displayName || id.safeId });
    this.results.set([]);
    this.searched.set(false);
  }

  protected clearRecipient(): void {
    if (this.sending()) { return; }
    this.recipient.set(null);
  }

  // ----- case -----

  protected onCaseSearch(ev: Event): void {
    const v = (ev.target as HTMLInputElement).value;
    this.caseTerm.set(v);
    this.caseSearch$.next(v.trim());
  }

  protected pickCase(c: CaseOverview): void {
    this.fileCase.set({ id: c.id, fileNumber: c.fileNumber, name: c.name });
    this.fileFolderId.set('');
    this.caseTerm.set('');
    this.caseResults.set([]);
    if (!this.referenceNumber().trim()) { this.referenceNumber.set(c.fileNumber); }
  }

  // ----- attachments -----

  /** Fetches the preset case documents and adds them as attachments. */
  private loadPresetDocuments(): void {
    const docs = this.presetDocuments();
    if (!docs.length) { return; }
    this.loadingAtt.set(true);
    forkJoin(docs.map((d) => this.docContent.content(d.id).pipe(
      map((c) => ({ d, b64: c?.base64content ?? '' })),
      catchError(() => of({ d, b64: '' }))))).subscribe((rows) => {
      const ok = rows.filter((r) => r.b64);
      const failed = rows.filter((r) => !r.b64).map((r) => r.d.name);
      this.attachments.update((list) => [...list,
        ...ok.map((r) => ({ name: r.d.name, content: r.b64, size: Math.floor(r.b64.length * 3 / 4) }))]);
      this.loadingAtt.set(false);
      if (failed.length) { this.error.set(this.transloco.translate('compose.attLoadError', { names: failed.join(', ') })); }
    });
  }

  private loadForwardedAttachments(seed: BeaMessage): void {
    const atts = (seed.attachments ?? []).filter((a) => !a.technicalAttachment);
    if (!atts.length) { return; }
    this.loadingAtt.set(true);
    forkJoin(atts.map((a) => a.content
      ? of({ name: a.alias || a.name, content: a.content, size: a.size })
      : this.api.getAttachment(this.senderSafeId(), seed.id, a.name).pipe(
        catchError(() => of(null))))).subscribe((results) => {
      const fetched: OutAttachment[] = [];
      for (const r of results) {
        if (r && r.content) { fetched.push({ name: (r as { alias?: string; name: string }).alias || r.name, content: r.content, size: r.size }); }
      }
      this.attachments.update((list) => [...list, ...fetched]);
      this.loadingAtt.set(false);
    });
  }

  protected onFiles(ev: Event): void {
    const input = ev.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    for (const f of files) {
      const reader = new FileReader();
      reader.onload = () => {
        const dataUrl = String(reader.result ?? '');
        const base64 = dataUrl.slice(dataUrl.indexOf(',') + 1);
        this.attachments.update((list) => [...list, { name: f.name, content: base64, size: f.size }]);
      };
      reader.readAsDataURL(f);
    }
  }

  protected removeAttachment(i: number): void {
    this.attachments.update((list) => list.filter((_, idx) => idx !== i));
  }

  // ----- send -----

  /** Assembles the send/draft request from the current form state. */
  private buildRequest(): BeaSendRequest {
    return {
      recipientSafeId: this.recipient()?.safeId ?? '',
      subject: this.subject().trim(),
      body: this.body(),
      referenceNumber: this.referenceNumber().trim(),
      referenceJustice: this.referenceJustice().trim(),
      attachments: this.attachments().map((a) => ({ name: a.name, content: a.content })),
      legalAuthorityCode: '',
      priorityCode: this.priorityCode(),
      eebRequested: this.eebRequested(),
      confidential: this.confidential(),
    };
  }

  protected send(): void {
    if (this.sending() || !this.recipient() || !this.canSend()) { return; }
    this.error.set(null);
    this.sending.set(true);
    const req = this.buildRequest();
    const rcpt = this.recipient()!;
    this.api.sendMessage(this.senderSafeId(), req).subscribe({
      next: (msg) => {
        const target = this.fileCase();
        if (target && this.fileToCase()) { this.fileSent(target, req, rcpt, msg); } else { this.sending.set(false); this.afterSent(); }
      },
      error: () => { this.sending.set(false); this.error.set(this.transloco.translate('beaCompose.error')); },
    });
  }

  /** Exports the sent message (.bea) and files it into the case; a failure there is only reported. */
  private fileSent(target: CaseRef, req: BeaSendRequest, rcpt: Recipient, msg: BeaMessage): void {
    const own = this.senderSafeId();
    const origin = beaOrigin(req.subject, new Date().toISOString(), own, this.senderLabel(),
      [{ name: rcpt.label, safeId: rcpt.safeId }], own);
    const fail = () => {
      this.sending.set(false);
      this.filingError.set(this.transloco.translate('compose.fileError', { fileNumber: target.fileNumber }));
      this.afterSent();
    };
    if (!msg?.id) { fail(); return; }
    this.api.exportMessage(own, msg.id).pipe(
      switchMap((exp) => exp.contentBase64
        ? fileSentMessage(this.cases, target.id, this.fileFolderId(), req.subject, 'beA', '.bea', exp.contentBase64, origin)
        : of(null)),
    ).subscribe({
      next: (id) => { if (!id) { fail(); return; } this.sending.set(false); this.afterSent(); },
      error: fail,
    });
  }

  private afterSent(): void {
    this.done.set(true);
    if (this.fileCase() && this.followUp()) { this.followupOpen.set(true); return; }
    if (!this.filingError()) { this.sent.emit(); }
  }

  protected onFollowupSave(draft: EventDraft): void {
    this.calendar.save(draft).subscribe({
      next: () => this.onFollowupClosed(),
      error: () => {
        this.filingError.set([this.filingError(), this.transloco.translate('sendFiling.followUpError')].filter(Boolean).join(' '));
        this.followupOpen.set(false);
      },
    });
  }

  protected onFollowupClosed(): void {
    this.followupOpen.set(false);
    if (!this.filingError()) { this.sent.emit(); }
  }

  protected saveDraft(): void {
    if (this.sending() || !this.canSaveDraft()) { return; }
    this.error.set(null);
    this.sending.set(true);
    this.savingDraft.set(true);
    this.api.saveDraft(this.senderSafeId(), this.buildRequest()).subscribe({
      next: () => { this.sending.set(false); this.savingDraft.set(false); this.draftSaved.emit(); },
      error: () => {
        this.sending.set(false); this.savingDraft.set(false);
        this.error.set(this.transloco.translate('beaCompose.draftError'));
      },
    });
  }

  protected tryClose(): void {
    if (this.sending() || this.followupOpen()) { return; }
    if (this.done()) { this.sent.emit(); return; }
    this.closed.emit();
  }

  protected formatSize(bytes: number): string {
    if (!bytes) { return ''; }
    if (bytes < 1024) { return `${bytes} B`; }
    if (bytes < 1024 * 1024) { return `${Math.round(bytes / 1024)} KB`; }
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }
}

// ---------- module-scope helpers ----------

function ensurePrefix(prefix: string, subject: string): string {
  const s = subject ?? '';
  return s.toLowerCase().startsWith(prefix.toLowerCase()) ? s : prefix + s;
}

function quoteReply(msg: BeaMessage, t: TranslocoService): string {
  const header = t.translate('beaCompose.quoteHeader', { from: msg.senderName || msg.senderSafeId });
  const quoted = (msg.body ?? '').split('\n').map((l) => '> ' + l).join('\n');
  return `${header}\n${quoted}`;
}

function quoteForward(msg: BeaMessage, t: TranslocoService): string {
  const lines = [
    '---------- ' + t.translate('beaCompose.forwardHeader') + ' ----------',
    `${t.translate('bea.from')}: ${msg.senderName || msg.senderSafeId}`,
    `${t.translate('beaCompose.subject')}: ${msg.subject}`,
    '',
    msg.body ?? '',
  ];
  return lines.join('\n');
}
