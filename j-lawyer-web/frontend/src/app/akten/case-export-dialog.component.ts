import { ChangeDetectionStrategy, Component, computed, inject, OnInit, output, signal } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { AuthService } from '../core/auth/auth.service';
import { ExportService, SyncedCase } from './export.service';

/**
 * Exports several cases as HTML pages (desktop: CaseExportDialog). Offers the cases the user has
 * enabled for the app, all of them selected.
 */
@Component({
  selector: 'jl-case-export-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule],
  template: `
    <div class="ed-backdrop" (click)="close()"></div>
    <div class="ed-dialog" role="dialog" aria-modal="true" [attr.aria-label]="'akten.export.cases.title' | transloco" (keydown.escape)="close()">
      <header class="ed-head"><h2>{{ 'akten.export.cases.title' | transloco }}</h2></header>
      <div class="ed-body">
        <p class="ed-hint">{{ 'akten.export.cases.hint' | transloco }}</p>
        @if (cases(); as list) {
          @if (list.length) {
            <div class="tools">
              <span>{{ 'akten.export.cases.selected' | transloco: { n: selected().size, total: list.length } }}</span>
              <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="selectAll(true)">{{ 'akten.export.cases.all' | transloco }}</button>
              <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="selectAll(false)">{{ 'akten.export.cases.none' | transloco }}</button>
            </div>
            <div class="cases">
              @for (c of list; track c.id) {
                <label><input type="checkbox" [checked]="selected().has(c.id)" [disabled]="busy()" (change)="toggle(c.id)" /> <b>{{ c.fileNumber }}</b> {{ c.name }}</label>
              }
            </div>
          } @else {
            <p>{{ 'akten.export.cases.empty' | transloco }}</p>
          }
        } @else if (!error()) {
          <p>{{ 'akten.loading' | transloco }}</p>
        }
        @if (error()) { <p class="ed-error" role="alert">{{ error() }}</p> }
      </div>
      <footer class="ed-foot">
        <button type="button" class="btn-ghost" [disabled]="busy()" (click)="close()">{{ 'akten.editor.cancel' | transloco }}</button>
        <button type="button" class="btn-primary" [disabled]="busy() || !selected().size" (click)="submit()">{{ (busy() ? 'akten.export.running' : 'akten.export.button') | transloco }}</button>
      </footer>
    </div>
  `,
  styleUrls: ['../settings/finance-editor.css'],
  styles: [`
    .tools { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; font-size: .8rem; color: var(--jl-ink-soft); }
    .tools span { flex: 1 1 auto; }
    .cases { max-height: 45vh; overflow-y: auto; border: 1px solid var(--jl-line); border-radius: 8px; padding: 6px 10px; }
    .cases label { display: block; padding: 4px 0; font-size: .88rem; cursor: pointer; }
  `],
})
export class CaseExportDialogComponent implements OnInit {
  readonly closed = output<void>();

  private readonly exports = inject(ExportService);
  private readonly auth = inject(AuthService);
  private readonly transloco = inject(TranslocoService);

  protected readonly cases = signal<SyncedCase[] | null>(null);
  private readonly unselected = signal<ReadonlySet<string>>(new Set());
  protected readonly selected = computed(() => new Set((this.cases() ?? []).map((c) => c.id).filter((id) => !this.unselected().has(id))));
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  ngOnInit(): void {
    this.exports.syncedCases(this.auth.user()?.username ?? '').subscribe({
      next: (list) => this.cases.set([...list].sort((a, b) => (a.fileNumber ?? '').localeCompare(b.fileNumber ?? '', undefined, { numeric: true }))),
      error: () => this.error.set(this.transloco.translate('akten.error')),
    });
  }

  protected toggle(id: string): void {
    this.unselected.update((ids) => { const next = new Set(ids); if (!next.delete(id)) { next.add(id); } return next; });
  }

  protected selectAll(all: boolean): void {
    this.unselected.set(new Set(all ? [] : (this.cases() ?? []).map((c) => c.id)));
  }

  protected submit(): void {
    this.busy.set(true);
    this.error.set('');
    this.exports.cases([...this.selected()]).subscribe({
      next: () => this.closed.emit(),
      error: (e: Error) => { this.busy.set(false); this.error.set(this.transloco.translate('akten.export.error', { reason: e.message })); },
    });
  }

  protected close(): void {
    if (!this.busy()) { this.closed.emit(); }
  }
}
