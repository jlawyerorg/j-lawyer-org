import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { CasesService } from './cases.service';

/**
 * Small modal to add a manual history entry to a case (desktop: "Historie" tab of ArchiveFilePanel,
 * date + time + text, "Hinzufügen"). Date/time default to now. Saves itself via
 * PUT /v6/cases/{id}/history and emits `saved` so the parent reloads the history; the principal is
 * set server-side. Rendered only while open (mounted via @if).
 */
@Component({
  selector: 'jl-history-add-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="backdrop" (click)="close.emit()"></div>
    <div class="dialog" role="dialog" aria-modal="true" aria-labelledby="hist-add-title">
      <header class="dh">
        <h2 id="hist-add-title">{{ 'akten.historyAdd.title' | transloco }}</h2>
        <button type="button" class="x" (click)="close.emit()" [attr.aria-label]="'akten.editor.cancel' | transloco">
          <jl-icon name="close" [size]="18" />
        </button>
      </header>

      <div class="db">
        <div class="row">
          <label class="fld">
            <span class="lbl">{{ 'akten.historyAdd.date' | transloco }}</span>
            <input type="date" [value]="date()" (input)="date.set($any($event.target).value)" />
          </label>
          <label class="fld">
            <span class="lbl">{{ 'akten.historyAdd.time' | transloco }}</span>
            <input type="time" [value]="time()" (input)="time.set($any($event.target).value)" />
          </label>
        </div>
        <label class="fld">
          <span class="lbl">{{ 'akten.historyAdd.text' | transloco }}</span>
          <textarea rows="4" [value]="text()" (input)="text.set($any($event.target).value)"
                    [placeholder]="'akten.historyAdd.placeholder' | transloco"></textarea>
        </label>
        @if (error()) { <p class="err">{{ 'akten.historyAdd.error' | transloco }}</p> }
      </div>

      <footer class="df">
        <span class="spacer"></span>
        <button type="button" class="btn" [disabled]="saving()" (click)="close.emit()">{{ 'akten.editor.cancel' | transloco }}</button>
        <button type="button" class="btn primary" [disabled]="!canSave()" (click)="submit()">
          {{ (saving() ? 'akten.historyAdd.saving' : 'akten.historyAdd.add') | transloco }}
        </button>
      </footer>
    </div>
  `,
  styles: [`
    :host { position: fixed; inset: 0; z-index: 60; display: grid; place-items: center; }
    .backdrop { position: absolute; inset: 0; background: rgba(6, 14, 22, .5); }
    .dialog {
      position: relative; width: min(480px, 95vw); max-height: 92dvh; display: flex; flex-direction: column;
      background: var(--jl-surface); color: var(--jl-ink); border: 1px solid var(--jl-line); border-radius: 14px;
      box-shadow: 0 24px 60px rgba(0,0,0,.32); overflow: hidden;
    }
    .dh { flex: none; display: flex; align-items: center; gap: 12px; padding: 14px 18px; border-bottom: 1px solid var(--jl-line); }
    .dh h2 { margin: 0; font-size: 1.05rem; font-weight: 800; flex: 1; }
    .x { display: inline-grid; place-items: center; width: 32px; height: 32px; border-radius: 8px; border: 0; background: transparent; color: var(--jl-ink-soft); cursor: pointer; }
    .x:hover { background: var(--jl-surface-alt); }
    .db { flex: 1 1 auto; min-height: 0; overflow-y: auto; padding: 14px 18px; display: flex; flex-direction: column; gap: 14px; }
    .row { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
    .fld { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
    .lbl { font-size: .72rem; font-weight: 700; color: var(--jl-ink-faint); text-transform: uppercase; letter-spacing: .03em; }
    input, textarea {
      font: inherit; font-size: .88rem; padding: 8px 10px; border: 1px solid var(--jl-line-strong);
      border-radius: 8px; background: var(--jl-surface); color: var(--jl-ink); width: 100%;
    }
    input:focus, textarea:focus { outline: none; border-color: var(--jl-blue); }
    textarea { resize: vertical; }
    .err { margin: 0; color: var(--jl-red); font-size: .84rem; }
    .df { flex: none; display: flex; align-items: center; gap: 10px; padding: 12px 18px; border-top: 1px solid var(--jl-line); }
    .spacer { flex: 1; }
    .btn { font: inherit; font-size: .85rem; font-weight: 650; padding: 8px 16px; border-radius: 8px; border: 1px solid var(--jl-line-strong); background: var(--jl-surface); color: var(--jl-ink); cursor: pointer; }
    .btn:hover:not(:disabled) { border-color: var(--jl-blue); }
    .btn:disabled { opacity: .5; cursor: default; }
    .btn.primary { background: var(--jl-blue); border-color: var(--jl-blue); color: #fff; }
    @media (max-width: 420px) { .row { grid-template-columns: 1fr; } }
  `],
})
export class HistoryAddDialogComponent {
  /** The case the entry is added to. */
  readonly caseId = input.required<string>();
  /** Emitted after the entry was stored. */
  readonly saved = output<void>();
  readonly close = output<void>();

  private readonly cases = inject(CasesService);

  protected readonly date = signal(localDate(new Date()));
  protected readonly time = signal(localTime(new Date()));
  protected readonly text = signal('');
  protected readonly saving = signal(false);
  protected readonly error = signal(false);

  /** The chosen local date + time, or null when the date is missing/invalid. */
  private readonly when = computed(() => {
    const d = this.date();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(d)) {
      return null;
    }
    const [hh, mm] = /^\d{2}:\d{2}/.test(this.time()) ? this.time().split(':').map(Number) : [0, 0];
    const [y, m, day] = d.split('-').map(Number);
    const dt = new Date(y, m - 1, day, hh, mm);
    return isNaN(dt.getTime()) ? null : dt;
  });

  protected readonly canSave = computed(() => !this.saving() && !!this.text().trim() && !!this.when());

  protected submit(): void {
    const when = this.when();
    if (!this.canSave() || !when) {
      return;
    }
    this.saving.set(true);
    this.error.set(false);
    this.cases.addHistory(this.caseId(), this.text().trim(), when).subscribe({
      next: () => { this.saving.set(false); this.saved.emit(); },
      error: () => { this.saving.set(false); this.error.set(true); },
    });
  }
}

function pad(n: number): string {
  return String(n).padStart(2, '0');
}

/** yyyy-MM-dd in local time (value format of <input type="date">). */
function localDate(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** HH:mm in local time (value format of <input type="time">). */
function localTime(d: Date): string {
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
