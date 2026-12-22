import {
  ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal, untracked,
} from '@angular/core';
import { switchMap } from 'rxjs/operators';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { BeaPreview } from '../shared/document-preview.models';
import { CasesService } from '../akten/cases.service';
import { BeaService } from './bea.service';
import { BeaMessage } from './bea.models';
import { BeaEebDialogComponent, EebMode } from './bea-eeb-dialog.component';

/** State of the eEB row: resolving access, actionable, not actionable, or already answered. */
type EebRowState = 'checking' | 'ready' | 'noAccess' | 'done';

/**
 * eEB action row for a beA message stored in a case (.bea document) — the web counterpart of the
 * eEB row in the desktop's BeaMessageContentUI. Shown only when an eEB was requested. Whether the
 * eEB can be answered depends on the message having gone to a postbox the user has access to: the
 * recipients stored in the document are matched against the user's beA postboxes (no fallback to
 * an arbitrary own postbox). Without access or without a beA session the row stays visible with
 * disabled buttons and an explanation.
 *
 * Before replying, the message is loaded from the postbox — a message archived in a case may long
 * have been deleted there, and then no eEB can be sent. The sent eEB response is filed without
 * asking in the same case and folder as the source document.
 */
@Component({
  selector: 'jl-bea-document-eeb',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, BeaEebDialogComponent],
  template: `
    @if (preview().eebRequested) {
      <div class="eeb-row" [class.done]="state() === 'done'">
        <jl-icon [name]="state() === 'done' ? 'check' : 'bell'" [size]="15" />
        <span class="eeb-text" [title]="hint() ? (hint()! | transloco) : ''">
          {{ text() | transloco: { date: doneDate() } }}
        </span>
        @if (state() !== 'done') {
          <button type="button" class="eeb-confirm" [disabled]="state() !== 'ready' || busy()"
                  [title]="hint() ? (hint()! | transloco) : ''" (click)="open('confirm')">
            <jl-icon name="check" [size]="14" /> {{ 'beaEeb.confirm' | transloco }}
          </button>
          <button type="button" class="eeb-reject" [disabled]="state() !== 'ready' || busy()"
                  [title]="hint() ? (hint()! | transloco) : ''" (click)="open('reject')">
            <jl-icon name="close" [size]="14" /> {{ 'beaEeb.reject' | transloco }}
          </button>
        }
      </div>
      @if (notice(); as n) { <p class="eeb-notice" [class.err]="n.error">{{ n.key | transloco }}</p> }
    }

    @if (dialog(); as d) {
      <jl-bea-eeb-dialog [safeId]="ownSafeId()!" [messageId]="d.message.id" [recipientSafeId]="d.message.senderSafeId"
                         [eebId]="d.message.eebId" [mode]="d.mode"
                         (done)="onSent($event, d.mode)" (alreadyAnswered)="onAlreadyAnswered()"
                         (closed)="dialog.set(null)" />
    }
  `,
  styles: [`
    :host { display: block; }
    .eeb-row {
      display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin: 12px 16px 0;
      padding: 9px 12px; border: 1px solid color-mix(in srgb, #ff9900 55%, var(--jl-line-strong));
      border-radius: 10px; background: color-mix(in srgb, #ff9900 14%, var(--jl-surface));
    }
    .eeb-row.done {
      border-color: color-mix(in srgb, var(--jl-green) 55%, var(--jl-line-strong));
      background: color-mix(in srgb, var(--jl-green) 14%, var(--jl-surface));
    }
    .eeb-row > jl-icon { flex: none; }
    .eeb-text { font-size: .84rem; font-weight: 600; color: var(--jl-ink); margin-right: auto; }
    .eeb-confirm, .eeb-reject {
      display: inline-flex; align-items: center; gap: 5px; font: inherit; font-size: .8rem; font-weight: 600;
      padding: 6px 12px; border-radius: 8px; border: 1px solid transparent; cursor: pointer;
    }
    .eeb-confirm { background: var(--jl-blue); color: #fff; }
    .eeb-confirm:hover:not(:disabled) { filter: brightness(1.06); }
    .eeb-reject { background: var(--jl-surface); color: var(--jl-ink); border-color: var(--jl-line-strong); }
    .eeb-reject:hover:not(:disabled) { border-color: var(--jl-red); color: var(--jl-red); }
    .eeb-confirm:disabled, .eeb-reject:disabled { opacity: .55; cursor: default; }
    .eeb-notice { margin: 6px 16px 0; font-size: .82rem; color: var(--jl-ink-soft); }
    .eeb-notice.err { color: var(--jl-red); }
  `],
})
export class BeaDocumentEebComponent {
  private readonly api = inject(BeaService);
  private readonly cases = inject(CasesService);

  /** The parsed .bea document (GET /v8/cases/document/{id}/bea). */
  readonly preview = input.required<BeaPreview>();
  /** Emitted after the eEB response was filed as a new document in the case. */
  readonly documentAdded = output<void>();

  protected readonly busy = signal(false);
  protected readonly dialog = signal<{ mode: EebMode; message: BeaMessage } | null>(null);
  protected readonly notice = signal<{ key: string; error: boolean } | null>(null);
  private readonly doneKey = signal<string | null>(null);
  protected readonly doneDate = signal('');

  /** The own postbox the message was addressed to, or null if the user has no access to it. */
  protected readonly ownSafeId = computed<string | null>(() => {
    if (this.api.sessionState() !== 'ok') { return null; }
    const recipients = (this.preview().recipientSafeIds ?? []).map((s) => s.toLowerCase());
    return this.api.postboxes().find((pb) => recipients.includes(pb.safeId.toLowerCase()))?.safeId ?? null;
  });

  protected readonly state = computed<EebRowState>(() => {
    if (this.doneKey()) { return 'done'; }
    if (this.api.sessionState() === 'loading') { return 'checking'; }
    return this.ownSafeId() ? 'ready' : 'noAccess';
  });

  protected readonly text = computed(() => {
    switch (this.state()) {
      case 'done': return this.doneKey()!;
      case 'checking': return 'beaEeb.checkingAccess';
      default: return 'beaEeb.requestedShort';
    }
  });

  protected readonly hint = computed(() => (this.state() === 'noAccess' ? 'beaEeb.noAccess' : null));

  constructor() {
    // Resolve access in the background (beA login runs once per app session and is cached).
    effect(() => {
      if (this.preview().eebRequested) {
        untracked(() => this.api.ensureSession());
      }
    });
    // A different document resets the row.
    effect(() => {
      this.preview();
      untracked(() => { this.doneKey.set(null); this.notice.set(null); this.dialog.set(null); });
    });
  }

  /** Loads the message from the postbox (it may have been deleted there) and opens the reply dialog. */
  protected open(mode: EebMode): void {
    const safeId = this.ownSafeId();
    const messageId = this.preview().messageId;
    if (!safeId || !messageId || this.busy()) { return; }
    this.notice.set(null);
    this.busy.set(true);
    this.api.getMessage(safeId, messageId, false).subscribe({
      next: (message) => { this.busy.set(false); this.dialog.set({ mode, message }); },
      error: () => { this.busy.set(false); this.notice.set({ key: 'beaEeb.notInPostbox', error: true }); },
    });
  }

  /** eEB sent: mark the row done and file the response next to the source document. */
  protected onSent(sent: BeaMessage, mode: EebMode): void {
    this.dialog.set(null);
    this.doneDate.set(new Date().toLocaleDateString('de-DE'));
    this.doneKey.set(mode === 'confirm' ? 'beaEeb.doneConfirmed' : 'beaEeb.doneRejected');
    this.fileResponse(sent, mode === 'confirm' ? 'Abgabe' : 'Ablehnung');
  }

  /** beA reports the eEB as already answered — no error from the user's perspective. */
  protected onAlreadyAnswered(): void {
    this.dialog.set(null);
    this.doneKey.set('beaEeb.alreadyAnswered');
  }

  private fileResponse(sent: BeaMessage, kind: string): void {
    const { caseId, folderId } = this.preview();
    const safeId = this.ownSafeId();
    if (!caseId || !safeId || !sent?.id) {
      this.notice.set({ key: 'beaEeb.saveError', error: true });
      return;
    }
    const fileName = `${sent.id}_eEb-${kind}.bea`.replace(/[\\/:*?"<>|]/g, '_');
    this.api.exportMessage(safeId, sent.id).pipe(
      switchMap((e) => this.cases.uploadDocument(caseId, fileName, e.contentBase64, folderId || undefined)),
    ).subscribe({
      next: () => { this.notice.set({ key: 'beaEeb.saved', error: false }); this.documentAdded.emit(); },
      error: () => this.notice.set({ key: 'beaEeb.saveError', error: true }),
    });
  }
}
