import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { ExportService } from './export.service';

/** "Exportieren" in the head of a case: the whole case as HTML pages or all documents as one PDF. */
@Component({
  selector: 'jl-case-export-menu',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <button type="button" class="hb" [disabled]="busy()" (click)="open.set(!open())" aria-haspopup="menu" [attr.aria-expanded]="open()">
      <jl-icon name="download" [size]="15" /> {{ (busy() ? 'akten.export.running' : 'akten.export.button') | transloco }}
    </button>
    @if (open()) {
      <div class="menu-backdrop" (click)="open.set(false)"></div>
      <div class="menu" role="menu" (keydown.escape)="open.set(false)">
        <button type="button" role="menuitem" (click)="html()"><jl-icon name="globe" [size]="15" /><span>{{ 'akten.export.html' | transloco }}<small>{{ 'akten.export.htmlHint' | transloco }}</small></span></button>
        <button type="button" role="menuitem" [disabled]="!hasDocuments()" (click)="open.set(false); pdf.emit()"><jl-icon name="doc" [size]="15" /><span>{{ 'akten.export.pdf' | transloco }}<small>{{ 'akten.export.pdfHint' | transloco }}</small></span></button>
      </div>
    }
  `,
  styles: [`
    :host { position: relative; display: inline-block; }
    .hb { display: inline-flex; align-items: center; gap: 6px; font: inherit; font-size: .78rem; font-weight: 650; color: var(--jl-ink-soft); background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 8px; padding: 6px 11px; cursor: pointer; }
    .hb:hover:not(:disabled) { border-color: var(--jl-blue); color: var(--jl-blue); }
    .hb:disabled { cursor: progress; opacity: .7; }
    .menu-backdrop { position: fixed; inset: 0; z-index: 40; }
    .menu { position: absolute; top: 36px; right: 0; z-index: 41; width: min(300px, 80vw); padding: 6px; background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 12px; box-shadow: 0 16px 40px rgba(0,0,0,.22); }
    .menu button { display: flex; align-items: flex-start; gap: 10px; width: 100%; padding: 8px 10px; border: 0; border-radius: 8px; background: transparent; color: var(--jl-ink); font: inherit; font-size: .86rem; text-align: left; cursor: pointer; }
    .menu button:hover:not(:disabled) { background: var(--jl-surface-alt); }
    .menu button:disabled { opacity: .45; cursor: default; }
    @media (max-width: 700px) { .menu { position: fixed; inset: auto 16px 16px; width: auto; } }
    small { display: block; color: var(--jl-ink-soft); font-size: .76rem; }
  `],
})
export class CaseExportMenuComponent {
  readonly caseId = input.required<string>();
  readonly hasDocuments = input(false);
  /** All documents shall be merged into one PDF. */
  readonly pdf = output<void>();

  private readonly exports = inject(ExportService);
  private readonly transloco = inject(TranslocoService);

  protected readonly open = signal(false);
  protected readonly busy = signal(false);

  protected html(): void {
    this.open.set(false);
    this.busy.set(true);
    this.exports.cases([this.caseId()]).subscribe({
      next: () => this.busy.set(false),
      error: (e: Error) => { this.busy.set(false); alert(this.transloco.translate('akten.export.error', { reason: e.message })); },
    });
  }
}
