import {
  afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, Injector, input, OnInit, output,
  signal, viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { forkJoin, of, Subject } from 'rxjs';
import { catchError, debounceTime, map, switchMap } from 'rxjs/operators';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { ContactsService } from '../contacts/contacts.service';
import { RecipientSuggestion } from '../contacts/contact.models';
import { CasesService } from '../akten/cases.service';
import { CaseOverview } from '../akten/case.models';
import { CaseRef, EventDraft } from '../calendar/calendar.models';
import { CalendarService } from '../calendar/calendar.service';
import { EventEditorComponent } from '../calendar/event-editor.component';
import { SendFilingComponent } from '../akten/send-filing.component';
import { fileSentMessage } from '../akten/send-filing.util';
import { emailOrigin } from '../akten/document-origin.util';
import { DocumentContentService } from '../shared/document-content.service';
import { EmailService } from './email.service';
import {
  CaseSuggestion, ComposeAttachment, ComposeMode, EmailTemplateContent, EmailTemplateInfo, Mailbox, MailMessage,
  SendMailRequest,
} from './email.models';

/** Cursor marker in email templates (PlaceHolders.CURSOR) — removed, the caret is placed there. */
const CURSOR_MARKER = '{{CURSOR}}';

/** Which recipient field an address-book suggestion applies to. */
type RecipField = 'to' | 'cc' | 'bcc';

/**
 * Modal composer for writing and sending mail (new / reply / reply-all / forward). Bodies are
 * composed as plain text (CSP-safe, no rich-text editor); replies/forwards quote the original as
 * text and carry the threading headers. Sending goes through {@link EmailService.sendMail}, which
 * also copies the message into the mailbox's Sent folder server-side.
 *
 * Email templates: the user picks a case (search, or a suggestion chip from the replied-to mail)
 * and a template; the server resolves the placeholders for that case
 * (GET /v6/templates/email/{name}/{caseId}). The template fills subject + text (a reply/forward
 * keeps its quote below the template text) and appends the template's To/Cc/Bcc like the desktop
 * client. As the composer is plain text, HTML templates are converted to plain text. Replacing
 * text the user already typed asks for confirmation first. HTML composition is a later phase.
 */
@Component({
  selector: 'jl-email-compose',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, SendFilingComponent, EventEditorComponent],
  template: `
    <div class="cmp-backdrop" (click)="tryClose()"></div>
    <div class="cmp-dialog" role="dialog" aria-modal="true">
      <header class="cmp-head">
        <h2>{{ titleKey() | transloco }}</h2>
        <button type="button" class="icon-btn" (click)="tryClose()" [attr.aria-label]="'compose.close' | transloco">
          <jl-icon name="close" [size]="18" />
        </button>
      </header>

      <div class="cmp-body">
        <div class="cmp-row">
          <label>{{ 'compose.from' | transloco }}</label>
          @if (mailboxes().length > 1) {
            <select [value]="from()" (change)="from.set($any($event.target).value)">
              @for (mb of mailboxes(); track mb.id) {
                <option [value]="mb.id">{{ mb.displayName || mb.emailAddress }} &lt;{{ mb.emailAddress }}&gt;</option>
              }
            </select>
          } @else {
            <span class="cmp-static">{{ fromLabel() }}</span>
          }
        </div>

        <div class="cmp-row cmp-tpl">
          <label>{{ 'compose.case' | transloco }}</label>
          <div class="cmp-tpl-fields">
            @if (tplCase(); as c) {
              <span class="cmp-case" [title]="c.fileNumber + ' ' + c.name">
                <jl-icon name="cases" [size]="13" />
                <span class="cmp-case-fn">{{ c.fileNumber }}</span>
                <span class="cmp-case-name">{{ c.name }}</span>
                <button type="button" class="cmp-case-x" (click)="clearCase()"
                        [attr.aria-label]="'compose.tpl.changeCase' | transloco" [title]="'compose.tpl.changeCase' | transloco">✕</button>
              </span>
            } @else {
              <div class="cmp-ac-wrap">
                <input type="search" [value]="caseTerm()" (input)="onCaseSearch($event)" (blur)="closeCaseResults()"
                       [placeholder]="'compose.tpl.casePlaceholder' | transloco" autocomplete="off" />
                @if (caseResults().length) {
                  <ul class="cmp-ac">
                    @for (r of caseResults(); track r.id) {
                      <li (mousedown)="$event.preventDefault()" (click)="pickCase(r)">
                        <span class="cmp-ac-fn">{{ r.fileNumber }}</span><span class="cmp-ac-name">{{ r.name }}</span>
                      </li>
                    }
                  </ul>
                }
              </div>
            }
          </div>
        </div>
        @if (!tplCase() && caseHints().length) {
          <div class="cmp-row">
            <label></label>
            <div class="cmp-chips">
              @for (h of caseHints(); track h.id) {
                <button type="button" class="cmp-chip" (click)="pickCase(h)" [title]="h.name">
                  <span class="cmp-case-fn">{{ h.fileNumber }}</span><span class="cmp-case-name">{{ h.name }}</span>
                </button>
              }
            </div>
          </div>
        }
        @if (tplCase(); as c) {
          <div class="cmp-row">
            <label>{{ 'sendFiling.label' | transloco }}</label>
            <jl-send-filing [caseId]="c.id" [disabled]="sending() || done()"
                            [(file)]="fileToCase" [(folderId)]="fileFolderId" [(followUp)]="followUp" />
          </div>
        }
        <div class="cmp-row cmp-tpl">
          <label>{{ 'compose.tpl.label' | transloco }}</label>
          <div class="cmp-tpl-fields">
            <select class="cmp-tpl-sel" [disabled]="!tplCase() || tplLoading() || !templates().length"
                    (change)="onTemplateChange($event)" [attr.aria-label]="'compose.tpl.label' | transloco">
              <option value="" [selected]="!tplName()">
                {{ (!templates().length ? 'compose.tpl.none' : tplCase() ? 'compose.tpl.choose' : 'compose.tpl.needCase') | transloco }}
              </option>
              @for (t of templates(); track t.name) {
                <option [value]="t.name" [selected]="t.name === tplName()">{{ t.name }}{{ isHtml(t.format) ? ' (HTML)' : '' }}</option>
              }
            </select>
          </div>
        </div>
        @if (tplLoading()) { <p class="muted cmp-note">{{ 'compose.tpl.loading' | transloco }}</p> }
        @if (tplHtmlNote()) { <p class="muted cmp-note">{{ 'compose.tpl.htmlConverted' | transloco }}</p> }

        <div class="cmp-row">
          <label>{{ 'compose.to' | transloco }}</label>
          <div class="cmp-ac-wrap">
            <input type="text" [value]="to()" (input)="onRecipientInput('to', $event)"
                   (keydown)="onRecipientKeydown('to', $event)" (blur)="closeAc()"
                   [placeholder]="'compose.toPlaceholder' | transloco" autocomplete="off" />
            @if (acField() === 'to') {
              <ul class="cmp-ac">
                @for (r of acItems(); track r.email; let i = $index) {
                  <li [class.sel]="i === acIndex()" (mousedown)="$event.preventDefault()" (click)="selectRecipient(r)">
                    <span class="cmp-ac-name">{{ r.label }}</span><span class="cmp-ac-mail">{{ r.email }}</span>
                  </li>
                }
              </ul>
            }
          </div>
          @if (!showCc()) {
            <button type="button" class="cmp-link" (click)="showCc.set(true)">{{ 'compose.addCc' | transloco }}</button>
          }
        </div>

        @if (openRecipientHints().length) {
          <div class="cmp-row">
            <label></label>
            <div class="cmp-chips">
              @for (r of openRecipientHints(); track r.email) {
                <button type="button" class="cmp-chip" (click)="addRecipient(r.email)" [title]="r.email">
                  <span class="cmp-case-fn">+</span><span class="cmp-case-name">{{ r.label }}</span>
                </button>
              }
            </div>
          </div>
        }

        @if (showCc()) {
          <div class="cmp-row">
            <label>{{ 'compose.cc' | transloco }}</label>
            <div class="cmp-ac-wrap">
              <input type="text" [value]="cc()" (input)="onRecipientInput('cc', $event)"
                     (keydown)="onRecipientKeydown('cc', $event)" (blur)="closeAc()" autocomplete="off" />
              @if (acField() === 'cc') {
                <ul class="cmp-ac">
                  @for (r of acItems(); track r.email; let i = $index) {
                    <li [class.sel]="i === acIndex()" (mousedown)="$event.preventDefault()" (click)="selectRecipient(r)">
                      <span class="cmp-ac-name">{{ r.label }}</span><span class="cmp-ac-mail">{{ r.email }}</span>
                    </li>
                  }
                </ul>
              }
            </div>
          </div>
          <div class="cmp-row">
            <label>{{ 'compose.bcc' | transloco }}</label>
            <div class="cmp-ac-wrap">
              <input type="text" [value]="bcc()" (input)="onRecipientInput('bcc', $event)"
                     (keydown)="onRecipientKeydown('bcc', $event)" (blur)="closeAc()" autocomplete="off" />
              @if (acField() === 'bcc') {
                <ul class="cmp-ac">
                  @for (r of acItems(); track r.email; let i = $index) {
                    <li [class.sel]="i === acIndex()" (mousedown)="$event.preventDefault()" (click)="selectRecipient(r)">
                      <span class="cmp-ac-name">{{ r.label }}</span><span class="cmp-ac-mail">{{ r.email }}</span>
                    </li>
                  }
                </ul>
              }
            </div>
          </div>
        }

        <div class="cmp-row">
          <label>{{ 'compose.subject' | transloco }}</label>
          <input type="text" [value]="subject()" (input)="subject.set($any($event.target).value)" autocomplete="off" />
        </div>

        <textarea #bodyArea class="cmp-text" [value]="body()" (input)="body.set($any($event.target).value)"
                  [placeholder]="'compose.bodyPlaceholder' | transloco"></textarea>

        @if (attachments().length || loadingAtt()) {
          <div class="cmp-atts">
            @if (loadingAtt()) {
              <span class="muted">{{ 'compose.loadingAtt' | transloco }}</span>
            }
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
          <button type="button" class="btn-primary" (click)="finish()">{{ 'compose.close' | transloco }}</button>
        } @else {
        <label class="cmp-attach-btn" [class.disabled]="sending()">
          <jl-icon name="paperclip" [size]="15" />
          <span>{{ 'compose.attach' | transloco }}</span>
          <input type="file" multiple hidden [disabled]="sending()" (change)="onFiles($event)" />
        </label>
        <span class="cmp-spacer"></span>
        <button type="button" class="btn-ghost" [disabled]="sending()" (click)="tryClose()">
          {{ 'compose.cancel' | transloco }}
        </button>
        <button type="button" class="btn-primary" [disabled]="sending() || !canSend()" (click)="send()">
          <jl-icon name="send" [size]="15" />
          <span>{{ (sending() ? 'compose.sending' : 'compose.send') | transloco }}</span>
        </button>
        }
      </footer>
    </div>
    @if (followupOpen()) {
      <jl-event-editor [presetCase]="followupCase()" (save)="onFollowupSave($event)" (close)="onFollowupClosed()" />
    }
  `,
  styleUrl: './email-compose.component.css',
})
export class EmailComposeComponent implements OnInit {
  private readonly api = inject(EmailService);
  private readonly contacts = inject(ContactsService);
  private readonly transloco = inject(TranslocoService);
  private readonly cases = inject(CasesService);
  private readonly injector = inject(Injector);
  private readonly calendar = inject(CalendarService);
  private readonly docContent = inject(DocumentContentService);

  readonly mailboxes = input.required<Mailbox[]>();
  readonly mailboxId = input.required<string>();
  readonly mode = input.required<ComposeMode>();
  readonly seed = input<MailMessage | null>(null);
  /** Case suggestions of the replied-to/forwarded mail — offered as one-click case picks for templates. */
  readonly caseHints = input<CaseSuggestion[]>([]);
  /** Case to preselect (send from a case): templates resolve against it, the message is filed into it. */
  readonly presetCase = input<CaseRef | null>(null);
  /** Folder of {@link presetCase} the sent message is filed into ('' = root). */
  readonly presetFolderId = input('');
  /** Case documents to attach (loaded on open). */
  readonly presetDocuments = input<{ id: string; name: string }[]>([]);
  /** Addresses offered as one-click recipients (e.g. the case's parties). */
  readonly recipientHints = input<RecipientSuggestion[]>([]);

  readonly sent = output<void>();
  readonly closed = output<void>();

  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly cc = signal('');
  protected readonly bcc = signal('');
  protected readonly showCc = signal(false);
  protected readonly subject = signal('');
  protected readonly body = signal('');
  protected readonly attachments = signal<ComposeAttachment[]>([]);
  protected readonly sending = signal(false);
  protected readonly loadingAtt = signal(false);
  protected readonly error = signal<string | null>(null);

  /** Filing into the case + follow-up after sending (desktop: "In Akte speichern", "Wiedervorlage"). */
  protected readonly fileToCase = signal(true);
  protected readonly fileFolderId = signal('');
  protected readonly followUp = signal(false);
  /** Sent (the dialog only offers "close" now); a filing failure is shown in {@link filingError}. */
  protected readonly done = signal(false);
  protected readonly filingError = signal<string | null>(null);
  protected readonly followupOpen = signal(false);

  private inReplyTo = '';
  private references = '';

  /** Template support: available templates, the case placeholders resolve against, the applied template. */
  protected readonly templates = signal<EmailTemplateInfo[]>([]);
  protected readonly tplCase = signal<CaseRef | null>(null);
  protected readonly tplName = signal('');
  protected readonly tplLoading = signal(false);
  protected readonly tplHtmlNote = signal(false);
  protected readonly caseTerm = signal('');
  protected readonly caseResults = signal<CaseOverview[]>([]);
  private readonly caseSearch$ = new Subject<string>();
  private readonly bodyArea = viewChild<ElementRef<HTMLTextAreaElement>>('bodyArea');
  /** Reply/forward quote kept below the template text. */
  private quoteBlock = '';
  /** Subject/body as last set programmatically — anything else means the user typed (→ confirm before replacing). */
  private autoSubject = '';
  private autoBody = '';

  /** Address-book typeahead: which field is active, its current suggestions, and the highlighted row. */
  protected readonly acField = signal<RecipField | null>(null);
  protected readonly acItems = signal<RecipientSuggestion[]>([]);
  protected readonly acIndex = signal(0);
  private readonly acInput$ = new Subject<{ field: RecipField; token: string }>();

  constructor() {
    // Debounced address-book search; switchMap drops superseded queries so only the latest lands.
    this.acInput$.pipe(
      debounceTime(180),
      switchMap(({ field, token }) => this.contacts.searchRecipients(token).pipe(map((items) => ({ field, items })))),
      takeUntilDestroyed(),
    ).subscribe(({ field, items }) => {
      this.acField.set(items.length ? field : null);
      this.acItems.set(items);
      this.acIndex.set(0);
    });
    this.caseSearch$.pipe(
      debounceTime(220),
      switchMap((q) => q.length < 2 ? of([] as CaseOverview[]) : this.cases.searchCases(q, 10)),
      takeUntilDestroyed(),
    ).subscribe((rows) => this.caseResults.set(rows));
    this.api.listTemplates().pipe(catchError(() => of([] as EmailTemplateInfo[])), takeUntilDestroyed())
      .subscribe((list) => this.templates.set(list));
  }

  protected readonly titleKey = computed(() => {
    switch (this.mode()) {
      case 'reply': return 'compose.titleReply';
      case 'replyAll': return 'compose.titleReplyAll';
      case 'forward': return 'compose.titleForward';
      default: return 'compose.titleNew';
    }
  });

  protected readonly fromLabel = computed(() => {
    const mb = this.mailboxes().find((m) => m.id === this.from());
    return mb ? `${mb.displayName || mb.emailAddress} <${mb.emailAddress}>` : '';
  });

  /** Case for the follow-up editor — the full preset (with lawyer/assistant for the default assignee) if unchanged. */
  protected readonly followupCase = computed(() => {
    const c = this.tplCase();
    const p = this.presetCase();
    return p && c && p.id === c.id ? p : c;
  });

  /** Recipient hints that are not yet in To/Cc/Bcc. */
  protected readonly openRecipientHints = computed(() => {
    const present = new Set([this.to(), this.cc(), this.bcc()].join(',').split(',').map((a) => addressOf(a)).filter(Boolean));
    return this.recipientHints().filter((r) => r.email && !present.has(addressOf(r.email)));
  });

  protected readonly canSend = computed(() =>
    !!(this.to().trim() || this.cc().trim() || this.bcc().trim()));

  ngOnInit(): void {
    this.from.set(this.mailboxId());
    const pc = this.presetCase();
    if (pc) { this.tplCase.set({ id: pc.id, fileNumber: pc.fileNumber, name: pc.name }); }
    this.fileFolderId.set(this.presetFolderId());
    this.initFromSeed();
    this.loadPresetDocuments();
    this.autoSubject = this.subject();
    this.autoBody = this.body();
  }

  private initFromSeed(): void {
    const seed = this.seed();
    const mode = this.mode();
    if (!seed || mode === 'new') { return; }

    const ownAddr = addressOf(this.mailboxes().find((m) => m.id === this.mailboxId())?.emailAddress ?? '');

    if (mode === 'reply' || mode === 'replyAll') {
      this.to.set(seed.from);
      this.subject.set(ensurePrefix('Re: ', seed.subject));
      if (mode === 'replyAll') {
        const others = [...seed.to, ...seed.cc]
          .filter((a) => { const e = addressOf(a); return e && e !== ownAddr && e !== addressOf(seed.from); });
        if (others.length) { this.cc.set(others.join(', ')); this.showCc.set(true); }
      }
      this.quoteBlock = quoteReply(seed, this.transloco);
      this.body.set('\n\n' + this.quoteBlock);
      this.inReplyTo = seed.messageId;
      this.references = [seed.references, seed.messageId].filter(Boolean).join(' ');
    } else if (mode === 'forward') {
      this.subject.set(ensurePrefix('Fwd: ', seed.subject));
      this.quoteBlock = quoteForward(seed, this.transloco);
      this.body.set('\n\n' + this.quoteBlock);
      this.loadForwardedAttachments(seed);
    }
  }

  /** Fetches the original message's non-inline attachments so a forward carries them along. */
  private loadForwardedAttachments(seed: MailMessage): void {
    const atts = (seed.attachments ?? []).filter((a) => !(a.inline && a.contentId));
    if (!atts.length) { return; }
    this.loadingAtt.set(true);
    forkJoin(atts.map((a) => this.api.getAttachment(this.mailboxId(), seed.messageRef, a.attachmentId)
      .pipe(catchError(() => of(null))))).subscribe((results) => {
      const fetched: ComposeAttachment[] = [];
      for (const full of results) {
        if (full?.contentBase64) {
          fetched.push({
            name: full.name, contentType: full.contentType, size: full.size,
            contentBase64: full.contentBase64, inline: false, contentId: '',
          });
        }
      }
      this.attachments.update((list) => [...list, ...fetched]);
      this.loadingAtt.set(false);
    });
  }

  /** Fetches the preset case documents and adds them as attachments. */
  private loadPresetDocuments(): void {
    const docs = this.presetDocuments();
    if (!docs.length) { return; }
    this.loadingAtt.set(true);
    forkJoin(docs.map((d) => this.docContent.content(d.id).pipe(
      map((c) => ({ d, b64: c?.base64content ?? '' })),
      catchError(() => of({ d, b64: '' }))))).subscribe((rows) => {
      const fetched: ComposeAttachment[] = [];
      const failed: string[] = [];
      for (const { d, b64 } of rows) {
        if (b64) {
          fetched.push({
            name: d.name, contentType: mimeOf(d.name), size: Math.floor(b64.length * 3 / 4),
            contentBase64: b64, inline: false, contentId: '',
          });
        } else { failed.push(d.name); }
      }
      this.attachments.update((list) => [...list, ...fetched]);
      this.loadingAtt.set(false);
      if (failed.length) { this.error.set(this.transloco.translate('compose.attLoadError', { names: failed.join(', ') })); }
    });
  }

  protected addRecipient(email: string): void {
    this.to.set(mergeRecipients(this.to(), email));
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
        this.attachments.update((list) => [...list, {
          name: f.name, contentType: f.type || 'application/octet-stream', size: f.size,
          contentBase64: base64, inline: false, contentId: '',
        }]);
      };
      reader.readAsDataURL(f);
    }
  }

  protected removeAttachment(i: number): void {
    this.attachments.update((list) => list.filter((_, idx) => idx !== i));
  }

  // ----- address-book typeahead -----

  private recipientSignal(field: RecipField) {
    return field === 'to' ? this.to : field === 'cc' ? this.cc : this.bcc;
  }

  protected onRecipientInput(field: RecipField, ev: Event): void {
    const value = (ev.target as HTMLInputElement).value;
    this.recipientSignal(field).set(value);
    const token = lastToken(value);
    if (token.length >= 2) {
      this.acInput$.next({ field, token });
    } else {
      this.closeAc();
    }
  }

  protected onRecipientKeydown(field: RecipField, ev: KeyboardEvent): void {
    if (this.acField() !== field || !this.acItems().length) { return; }
    switch (ev.key) {
      case 'ArrowDown': this.acIndex.update((i) => Math.min(this.acItems().length - 1, i + 1)); ev.preventDefault(); break;
      case 'ArrowUp': this.acIndex.update((i) => Math.max(0, i - 1)); ev.preventDefault(); break;
      case 'Enter': this.selectRecipient(this.acItems()[this.acIndex()]); ev.preventDefault(); break;
      case 'Escape': this.closeAc(); break;
    }
  }

  protected selectRecipient(item: RecipientSuggestion): void {
    const field = this.acField();
    if (!field || !item) { return; }
    const sig = this.recipientSignal(field);
    sig.set(replaceLastToken(sig(), item.email));
    this.closeAc();
  }

  protected closeAc(): void {
    this.acField.set(null);
    this.acItems.set([]);
    this.acIndex.set(0);
  }

  // ----- templates -----

  protected isHtml(format: string): boolean {
    return /html/i.test(format ?? '');
  }

  protected onCaseSearch(ev: Event): void {
    const v = (ev.target as HTMLInputElement).value;
    this.caseTerm.set(v);
    this.caseSearch$.next(v.trim());
  }

  protected closeCaseResults(): void {
    this.caseResults.set([]);
  }

  protected pickCase(c: { id: string; fileNumber: string; name: string }): void {
    if (this.tplCase()?.id !== c.id) { this.fileFolderId.set(''); }
    this.tplCase.set({ id: c.id, fileNumber: c.fileNumber, name: c.name });
    this.caseTerm.set('');
    this.caseResults.set([]);
  }

  /** Drops the case (and the template selection); already applied text stays. */
  protected clearCase(): void {
    this.tplCase.set(null);
    this.tplName.set('');
  }

  protected onTemplateChange(ev: Event): void {
    const sel = ev.target as HTMLSelectElement;
    const name = sel.value;
    const c = this.tplCase();
    if (!name || !c) { this.tplName.set(name); return; }
    const userEdited = this.subject() !== this.autoSubject || this.body().trim() !== this.autoBody.trim();
    if (userEdited && !confirm(this.transloco.translate('compose.tpl.confirmReplace'))) {
      sel.value = this.tplName();
      return;
    }
    this.tplLoading.set(true);
    this.error.set(null);
    this.api.templateForCase(name, c.id).subscribe({
      next: (tpl) => { this.tplLoading.set(false); this.tplName.set(name); this.applyTemplate(tpl); },
      error: () => {
        this.tplLoading.set(false);
        sel.value = this.tplName();
        this.error.set(this.transloco.translate('compose.tpl.loadError'));
      },
    });
  }

  /** Fills subject + text from a resolved template and appends its recipients (if not yet present). */
  private applyTemplate(tpl: EmailTemplateContent): void {
    const html = this.isHtml(tpl.mimeType);
    this.tplHtmlNote.set(html);
    let text = html ? htmlToText(tpl.body) : tpl.body;
    const cursor = text.indexOf(CURSOR_MARKER);
    text = text.split(CURSOR_MARKER).join('');
    const full = this.quoteBlock ? `${text}\n\n${this.quoteBlock}` : text;

    if (tpl.subject.trim()) { this.subject.set(tpl.subject.trim()); }
    this.body.set(full);
    this.to.set(mergeRecipients(this.to(), tpl.to));
    this.cc.set(mergeRecipients(this.cc(), tpl.cc));
    this.bcc.set(mergeRecipients(this.bcc(), tpl.bcc));
    if (this.cc() || this.bcc()) { this.showCc.set(true); }
    this.autoSubject = this.subject();
    this.autoBody = full;

    const pos = cursor >= 0 ? cursor : text.length;
    afterNextRender(() => {
      const el = this.bodyArea()?.nativeElement;
      if (!el) { return; }
      el.focus();
      el.setSelectionRange(pos, pos);
    }, { injector: this.injector });
  }

  protected send(): void {
    if (this.sending() || !this.canSend()) { return; }
    this.error.set(null);
    this.sending.set(true);
    const req: SendMailRequest = {
      to: this.to().trim(),
      cc: this.cc().trim(),
      bcc: this.bcc().trim(),
      subject: this.subject(),
      body: this.body(),
      contentType: 'text/plain',
      attachments: this.attachments(),
      priority: '',
      readReceipt: false,
      inReplyTo: this.inReplyTo,
      references: this.references,
    };
    const target = this.tplCase();
    if (!target || !this.fileToCase()) {
      this.api.sendMail(this.from(), req).subscribe({
        next: () => { this.sending.set(false); this.afterSent(); },
        error: () => { this.sending.set(false); this.error.set(this.transloco.translate('compose.error')); },
      });
      return;
    }
    this.api.sendMailReturningEml(this.from(), req).subscribe({
      next: (eml) => this.fileSent(target, req, eml),
      error: () => { this.sending.set(false); this.error.set(this.transloco.translate('compose.error')); },
    });
  }

  /** Files the sent .eml into the case; a failure there leaves the message sent and is only reported. */
  private fileSent(target: CaseRef, req: SendMailRequest, eml: string): void {
    const own = this.mailboxes().map((m) => m.emailAddress);
    const fromAddr = this.mailboxes().find((m) => m.id === this.from())?.emailAddress ?? '';
    const toList = [req.to, req.cc].join(',').split(',').map((a) => a.trim()).filter(Boolean);
    const origin = emailOrigin(req.subject, new Date().toISOString(), fromAddr, toList, own);
    const fail = () => {
      this.sending.set(false);
      this.filingError.set(this.transloco.translate('compose.fileError', { fileNumber: target.fileNumber }));
      this.afterSent();
    };
    if (!eml) { fail(); return; }
    fileSentMessage(this.cases, target.id, this.fileFolderId(), req.subject, 'E-Mail', '.eml', eml, origin).subscribe({
      next: () => { this.sending.set(false); this.afterSent(); },
      error: fail,
    });
  }

  /** After a successful send: open the follow-up editor if requested, else close (unless there is something to report). */
  private afterSent(): void {
    this.done.set(true);
    if (this.tplCase() && this.followUp()) { this.followupOpen.set(true); return; }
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

  protected finish(): void {
    this.sent.emit();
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

/** Best-effort MIME type from a file name (case documents carry no content type). */
function mimeOf(name: string): string {
  const ext = (name.split('.').pop() ?? '').toLowerCase();
  const m: Record<string, string> = {
    pdf: 'application/pdf', txt: 'text/plain', html: 'text/html', htm: 'text/html', eml: 'message/rfc822',
    png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', tif: 'image/tiff', tiff: 'image/tiff',
    doc: 'application/msword', docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    xls: 'application/vnd.ms-excel', xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    odt: 'application/vnd.oasis.opendocument.text', ods: 'application/vnd.oasis.opendocument.spreadsheet',
    xml: 'application/xml', zip: 'application/zip',
  };
  return m[ext] ?? 'application/octet-stream';
}

/** The recipient token currently being typed: everything after the last comma, trimmed. */
function lastToken(value: string): string {
  return value.slice(value.lastIndexOf(',') + 1).trim();
}

/** Replaces the last (in-progress) token with the picked address and leaves a trailing ", ". */
function replaceLastToken(value: string, email: string): string {
  const parts = value.split(',');
  parts[parts.length - 1] = email;
  return parts.map((p) => p.trim()).filter(Boolean).join(', ') + ', ';
}

/** Appends the template's addresses to a recipient field, skipping ones already present. */
function mergeRecipients(current: string, add: string): string {
  const existing = current.split(',').map((a) => addressOf(a)).filter(Boolean);
  const extra = (add ?? '').split(/[,;]/).map((a) => a.trim()).filter((a) => a && !existing.includes(addressOf(a)));
  if (!extra.length) { return current; }
  const base = current.split(',').map((a) => a.trim()).filter(Boolean);
  return [...base, ...extra].join(', ');
}

/** Extracts the bare email address (lowercased) from a "Name <a@b.de>" or "a@b.de" string. */
function addressOf(s: string): string {
  const m = /<([^>]+)>/.exec(s);
  return (m ? m[1] : s).trim().toLowerCase();
}

/** Ensures the subject starts with the given prefix (case-insensitive), avoiding "Re: Re:". */
function ensurePrefix(prefix: string, subject: string): string {
  const s = subject ?? '';
  return s.toLowerCase().startsWith(prefix.toLowerCase()) ? s : prefix + s;
}

function bodyAsText(msg: MailMessage): string {
  const isHtml = /html/i.test(msg.bodyContentType);
  return isHtml ? htmlToText(msg.body ?? '') : (msg.body ?? '');
}

/** Crudely converts HTML to readable plain text (strip tags, decode common entities). */
function htmlToText(html: string): string {
  return html
    .replace(/<(style|script|head)[^>]*>[\s\S]*?<\/\1>/gi, '')
    .replace(/<\s*(br|\/p|\/div|\/tr|\/li|\/h[1-6])\s*\/?\s*>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

/** Reply quote: an attribution line followed by the original body prefixed with "> ". */
function quoteReply(msg: MailMessage, t: TranslocoService): string {
  const header = t.translate('compose.quoteHeader', { from: msg.from, date: formatWhen(msg.date, t) });
  const quoted = bodyAsText(msg).split('\n').map((l) => '> ' + l).join('\n');
  return `${header}\n${quoted}`;
}

/** Forward block: a "forwarded message" banner with the original headers, then the body. */
function quoteForward(msg: MailMessage, t: TranslocoService): string {
  const lines = [
    '---------- ' + t.translate('compose.forwardHeader') + ' ----------',
    `${t.translate('email.from')}: ${msg.from}`,
    `${t.translate('email.date')}: ${formatWhen(msg.date, t)}`,
    `${t.translate('email.to')}: ${msg.to.join(', ')}`,
    `${t.translate('compose.subject')}: ${msg.subject}`,
    '',
    bodyAsText(msg),
  ];
  return lines.join('\n');
}

function formatWhen(iso: string | null, t: TranslocoService): string {
  if (!iso) { return ''; }
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) { return ''; }
  return new Intl.DateTimeFormat(t.getActiveLang(), { dateStyle: 'medium', timeStyle: 'short' }).format(d);
}
