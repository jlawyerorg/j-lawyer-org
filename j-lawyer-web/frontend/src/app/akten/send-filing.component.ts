import { ChangeDetectionStrategy, Component, effect, inject, input, model, signal, untracked } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { CasesService } from './cases.service';
import { FilingFolderOption, flattenCaseFolders } from './send-filing.util';

/**
 * Send options of a composer once a case is chosen — the web counterpart of the desktop send
 * dialogs' "In Akte speichern" + folder + "Wiedervorlage/Frist anlegen": whether the sent message
 * is filed into the case, into which folder, and whether a follow-up is created afterwards.
 * Loads the case's folder tree whenever the case changes; a preset folder is kept if it exists.
 */
@Component({
  selector: 'jl-send-filing',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule],
  template: `
    <div class="sf">
      <label class="sf-check">
        <input type="checkbox" [checked]="file()" [disabled]="disabled()" (change)="file.set($any($event.target).checked)" />
        <span>{{ 'sendFiling.file' | transloco }}</span>
      </label>
      <select class="sf-folder" [disabled]="disabled() || !file()" [value]="folderId()"
              (change)="folderId.set($any($event.target).value)" [attr.aria-label]="'sendFiling.folder' | transloco">
        @for (f of folders(); track f.id) {
          <option [value]="f.id" [selected]="f.id === folderId()">{{ indent(f.depth) }}{{ f.name }}</option>
        }
      </select>
      <label class="sf-check">
        <input type="checkbox" [checked]="followUp()" [disabled]="disabled()" (change)="followUp.set($any($event.target).checked)" />
        <span>{{ 'sendFiling.followUp' | transloco }}</span>
      </label>
    </div>
  `,
  styles: [`
    :host { display: contents; }
    .sf { flex: 1 1 auto; min-width: 0; display: flex; align-items: center; flex-wrap: wrap; gap: 6px 14px; }
    .sf-check { display: inline-flex; align-items: center; gap: 6px; font-size: .84rem; color: var(--jl-ink); cursor: pointer; width: auto !important; }
    .sf-check input { flex: none; margin: 0; }
    .sf-folder {
      flex: 1 1 160px; min-width: 0; max-width: 260px; font: inherit; font-size: .84rem; color: var(--jl-ink);
      padding: 5px 8px; border: 1px solid var(--jl-line-strong); border-radius: 8px; background: var(--jl-surface);
    }
    .sf-folder:disabled { opacity: .55; }
  `],
})
export class SendFilingComponent {
  private readonly cases = inject(CasesService);
  private readonly transloco = inject(TranslocoService);

  /** The case the message is filed into. */
  readonly caseId = input.required<string>();
  readonly disabled = input(false);

  /** File the sent message into the case. */
  readonly file = model(true);
  /** Target folder id ('' = case root). */
  readonly folderId = model('');
  /** Open the follow-up editor after sending. */
  readonly followUp = model(false);

  protected readonly folders = signal<FilingFolderOption[]>([]);

  constructor() {
    effect((onCleanup) => {
      const id = this.caseId();
      const rootLabel = this.transloco.translate('sendFiling.root');
      this.folders.set(flattenCaseFolders(null, rootLabel));
      const sub = this.cases.caseFolders(id).subscribe((root) => {
        const opts = flattenCaseFolders(root, rootLabel);
        this.folders.set(opts);
        const current = untracked(this.folderId);
        if (current && !opts.some((o) => o.id === current)) { this.folderId.set(''); }
      });
      onCleanup(() => sub.unsubscribe());
    });
  }

  protected indent(depth: number): string { return depth > 0 ? '\u00a0\u00a0'.repeat(depth) : ''; }
}
