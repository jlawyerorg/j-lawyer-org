import { ChangeDetectionStrategy, Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { Observable } from 'rxjs';
import { IconComponent } from '../shared/icon.component';
import { PositionTemplate, TimesheetPosition } from './case.models';
import { CasesService } from './cases.service';
import { formatDurationMs, positionData, serverMessage, toLocalInput, toServerDateTime } from './timesheet.util';

/**
 * Shown after a timer was stopped in the case header: adjust rate, activity and times of the entry, or
 * discard it. Closing the dialog keeps the entry as it was stopped. Web counterpart of the desktop's
 * {@code TimesheetQuickStopDialog}.
 */
@Component({
  selector: 'jl-timesheet-quick-stop',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="backdrop" (click)="closed.emit(false)"></div>
    <div class="dialog" role="dialog" aria-modal="true" aria-labelledby="qs-title" (keydown.escape)="closed.emit(false)">
      <header>
        <h2 id="qs-title">{{ 'akten.zeiten.quick.stoppedTitle' | transloco }}</h2>
        <button type="button" class="x" (click)="closed.emit(false)" [attr.aria-label]="'preview.close' | transloco"><jl-icon name="close" [size]="18" /></button>
      </header>
      <div class="body">
        <label>{{ 'akten.zeiten.pos.rateName' | transloco }}
          <select (change)="rate.set($any($event.target).value)">
            @for (n of rates(); track n) { <option [value]="n" [selected]="n === rate()">{{ n }}</option> }
          </select>
        </label>
        <label>{{ 'akten.zeiten.pos.activity' | transloco }}
          <textarea rows="3" [value]="position().description" (input)="activity.set($any($event.target).value)"></textarea>
        </label>
        <div class="row">
          <label>{{ 'akten.zeiten.pos.start' | transloco }}
            <input type="datetime-local" [value]="start()" (input)="start.set($any($event.target).value)" />
          </label>
          <label>{{ 'akten.zeiten.pos.stop' | transloco }}
            <input type="datetime-local" [value]="stop()" (input)="stop.set($any($event.target).value)" />
          </label>
          <span class="duration">{{ duration() }}</span>
        </div>
        @if (start() && stop() && stop() < start()) { <p class="warn" role="alert">{{ 'akten.zeiten.pos.endBeforeStart' | transloco }}</p> }
        @if (error()) { <p class="warn" role="alert">{{ error() }}</p> }
      </div>
      <footer>
        <button type="button" class="danger" [disabled]="busy()" (click)="discard()">{{ 'akten.zeiten.quick.discard' | transloco }}</button>
        <span class="spacer"></span>
        <button type="button" class="primary" [disabled]="busy() || !duration()" (click)="save()">{{ 'akten.editor.save' | transloco }}</button>
      </footer>
    </div>
  `,
  styles: [`
    :host { position: fixed; inset: 0; z-index: 60; display: grid; place-items: center; }
    .backdrop { position: absolute; inset: 0; background: rgba(6, 14, 22, .5); }
    .dialog { position: relative; width: min(560px, 95vw); max-height: 92dvh; display: flex; flex-direction: column; overflow: hidden;
      background: var(--jl-surface); border: 1px solid var(--jl-line); border-radius: 14px; box-shadow: 0 24px 60px rgba(0, 0, 0, .32); }
    header, footer { display: flex; align-items: center; gap: 10px; padding: 12px 18px; }
    header { border-bottom: 1px solid var(--jl-line); }
    footer { border-top: 1px solid var(--jl-line); }
    h2 { flex: 1; margin: 0; font-size: 1.05rem; font-weight: 800; }
    .body { overflow-y: auto; padding: 14px 18px; display: flex; flex-direction: column; gap: 12px; }
    label { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 5px; font-size: .8rem; font-weight: 650; color: var(--jl-ink-faint); }
    input, select, textarea { font: inherit; font-size: .88rem; font-weight: 400; padding: 8px 10px; width: 100%; color: var(--jl-ink);
      background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 8px; }
    textarea { resize: vertical; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
    .duration { padding: 8px 0; font-weight: 700; min-width: 56px; white-space: nowrap; }
    .spacer { flex: 1; }
    .warn { margin: 0; font-size: .82rem; color: var(--jl-red); }
    button { font: inherit; font-size: .85rem; font-weight: 650; padding: 8px 16px; border-radius: 8px; cursor: pointer;
      color: var(--jl-ink); background: var(--jl-surface); border: 1px solid var(--jl-line-strong); }
    button:disabled { opacity: .5; cursor: default; }
    button.x { padding: 6px; border: 0; }
    button.primary { color: #fff; background: var(--jl-blue); border-color: var(--jl-blue); }
    button.danger { color: var(--jl-red); }
  `],
})
export class TimesheetQuickStopComponent implements OnInit {
  readonly position = input.required<TimesheetPosition>();
  /** Emits whether the entry was changed or deleted. */
  readonly closed = output<boolean>();

  private readonly cases = inject(CasesService);
  private readonly transloco = inject(TranslocoService);

  private readonly templates = signal<PositionTemplate[]>([]);
  protected readonly rate = signal('');
  protected readonly activity = signal('');
  protected readonly start = signal('');
  protected readonly stop = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  /** The rates allowed in the project; the current one stays selectable even if it is no longer allowed. */
  protected readonly rates = computed(() => [...new Set([...this.templates().map((t) => t.name), this.position().name])]);
  /** "h:mm h", or '' if the times are incomplete or the end lies before the start. */
  protected readonly duration = computed(() => {
    const ms = Date.parse(this.stop()) - Date.parse(this.start());
    return ms >= 0 ? formatDurationMs(ms) + ' h' : '';
  });

  ngOnInit(): void {
    const p = this.position();
    this.rate.set(p.name);
    this.activity.set(p.description);
    this.start.set(toLocalInput(p.started));
    this.stop.set(toLocalInput(p.stopped));
    this.cases.positionTemplates(p.timesheetId).subscribe((t) => this.templates.set(t));
  }

  protected save(): void {
    const p = this.position();
    // the price only follows the rate if another one was chosen, it may have been agreed individually
    const template = this.rate() === p.name ? undefined : this.templates().find((t) => t.name === this.rate());
    this.write('akten.zeiten.saveError', this.cases.updatePosition(p.timesheetId, p.id, {
      ...positionData(p),
      name: this.rate(),
      description: this.activity().trim(),
      unitPrice: template?.unitPrice ?? p.unitPrice,
      taxRate: template?.taxRate ?? p.taxRate,
      started: toServerDateTime(this.start()),
      stopped: toServerDateTime(this.stop()),
    }));
  }

  protected discard(): void {
    const p = this.position();
    if (confirm(this.transloco.translate('akten.zeiten.quick.discardConfirm'))) {
      this.write('akten.zeiten.quick.discardError', this.cases.deletePosition(p.timesheetId, p.id));
    }
  }

  private write(errorKey: string, call: Observable<unknown>): void {
    this.busy.set(true);
    this.error.set('');
    call.subscribe({
      next: () => this.closed.emit(true),
      error: (e: unknown) => {
        this.busy.set(false);
        this.error.set(`${this.transloco.translate(errorKey)} ${serverMessage(e)}`.trim());
      },
    });
  }
}
