import {
  ChangeDetectionStrategy, Component, computed, DestroyRef, effect, inject, input, output, signal, untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { firstValueFrom, interval } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ProfileService } from '../settings/profile.service';
import { TimesheetConfigService } from '../settings/timesheet-config.service';
import { IconComponent } from '../shared/icon.component';
import { TimesheetPosition } from './case.models';
import { CasesService } from './cases.service';
import { TimesheetTrackingService } from './timesheet-tracking.service';
import { positionData, runningElapsed, serverMessage } from './timesheet.util';

/** A problem the user can solve: shown as a hint instead of starting a timer. */
class QuickStartHint extends Error {}

/**
 * Time tracking with one click in the case header, the web counterpart of the desktop's
 * {@code TimesheetQuickStart}. Starts a timer in the project of the user's last entry (otherwise the
 * first open project, otherwise a project created on the fly) and turns into a blinking stop button
 * with the elapsed time while a timer of the user runs in this case.
 */
@Component({
  selector: 'jl-timesheet-quick-start',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    @if (running(); as r) {
      <button type="button" class="qs running" [disabled]="disabled()" (click)="stop(r)"
              [attr.aria-label]="'akten.zeiten.quick.stop' | transloco: { name: r.name }"
              [title]="'akten.zeiten.quick.stop' | transloco: { name: r.name }">
        <jl-icon name="stop" [size]="15" /> <span class="time">{{ elapsed() }}</span>
      </button>
    } @else {
      <button type="button" class="qs" [disabled]="disabled()" (click)="start()"
              [attr.aria-label]="'akten.zeiten.quick.start' | transloco" [title]="'akten.zeiten.quick.start' | transloco">
        <jl-icon name="play" [size]="15" />
      </button>
    }
    @if (hint()) {
      <div class="hint" role="alert">
        <span>{{ hint() }}</span>
        <button type="button" (click)="hint.set('')" [attr.aria-label]="'preview.close' | transloco"><jl-icon name="close" [size]="14" /></button>
      </div>
    }
  `,
  styles: [`
    :host { display: inline-flex; align-items: flex-start; }
    .qs { display: inline-flex; align-items: center; gap: 6px; font: inherit; font-size: .78rem; font-weight: 650; padding: 6px 9px;
      color: var(--jl-ink-soft); background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 8px; cursor: pointer; }
    .qs:hover:not(:disabled) { border-color: var(--jl-blue); color: var(--jl-blue); }
    .qs:disabled { opacity: .5; cursor: default; }
    .qs.running { color: var(--jl-green, #1a7f37); border-color: currentColor; }
    .qs.running jl-icon { animation: qs-blink 1s steps(2, jump-none) infinite; }
    .time { font-variant-numeric: tabular-nums; }
    @keyframes qs-blink { from { opacity: 1; } to { opacity: .25; } }
    @media (prefers-reduced-motion: reduce) { .qs.running jl-icon { animation: none; } }
    /* placed within the sticky case header, so that it is not cut off at the edge of the pane */
    .hint { position: absolute; z-index: 5; left: 22px; right: 22px; margin: 36px 0 0 auto; max-width: 420px; display: flex; gap: 8px; align-items: flex-start;
      padding: 10px 12px; font-size: .82rem; white-space: pre-line; color: var(--jl-ink); background: var(--jl-surface);
      border: 1px solid #f0c67a; border-radius: 10px; box-shadow: 0 10px 30px rgba(4, 12, 20, .25); }
    .hint span { flex: 1; }
    .hint button { border: 0; background: transparent; color: var(--jl-ink-soft); cursor: pointer; padding: 2px; }
  `],
})
export class TimesheetQuickStartComponent {
  readonly caseId = input.required<string>();
  readonly fileNumber = input('');
  readonly caseName = input('');
  readonly archived = input(false);

  /** A timer was started or stopped, or a project was created. */
  readonly changed = output<void>();
  /** The entry that was just stopped, for the follow-up dialog. */
  readonly stopped = output<TimesheetPosition>();

  private readonly cases = inject(CasesService);
  private readonly tracking = inject(TimesheetTrackingService);
  private readonly profile = inject(ProfileService);
  private readonly config = inject(TimesheetConfigService);
  private readonly auth = inject(AuthService);
  private readonly transloco = inject(TranslocoService);

  protected readonly running = signal<TimesheetPosition | null>(null);
  protected readonly hint = signal('');
  private readonly busy = signal(false);
  private readonly now = signal(Date.now());
  /** Invalidates loads that were started before a newer state was known. */
  private generation = 0;
  private destroyed = false;

  protected readonly disabled = computed(() => this.busy() || this.archived() || !this.auth.hasRole('writeArchiveFileRole'));
  protected readonly elapsed = computed(() => {
    const r = this.running();
    return r ? runningElapsed(r, this.now()) : '';
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => (this.destroyed = true));
    effect(() => {
      this.caseId();
      untracked(() => { this.running.set(null); this.hint.set(''); });
    });
    effect(() => {
      const caseId = this.caseId();
      this.tracking.revision();
      untracked(() => this.load(caseId));
    });
    interval(1000).pipe(takeUntilDestroyed()).subscribe(() => {
      if (this.running()) {
        this.now.set(Date.now());
      }
    });
  }

  private load(caseId: string): void {
    const generation = ++this.generation;
    this.cases.lastPositions(caseId).subscribe({
      next: (rows) => {
        if (generation === this.generation) {
          this.show(rows.find((p) => p.running) ?? null);
        }
      },
      error: () => undefined, // keep the last known state
    });
  }

  private show(p: TimesheetPosition | null): void {
    this.now.set(Date.now());
    this.running.set(p);
  }

  protected start(): Promise<void> {
    return this.run('akten.zeiten.quick.startError', (caseId) => this.startTimer(caseId));
  }

  protected stop(r: TimesheetPosition): Promise<void> {
    return this.run('akten.zeiten.quick.stopError', async (caseId) => {
      // the entry may have been edited or stopped elsewhere since it was loaded
      const current = (await firstValueFrom(this.cases.lastPositions(caseId))).find((p) => p.id === r.id);
      if (current?.running) {
        const entry = await firstValueFrom(this.cases.stopPosition(current.timesheetId, current.id, positionData(current)));
        if (!this.destroyed) {
          this.stopped.emit(entry);
        }
      }
      return null;
    });
  }

  /** Runs an action for the current case; its result is the timer running afterwards. */
  private async run(errorKey: string, action: (caseId: string) => Promise<TimesheetPosition | null>): Promise<void> {
    if (this.disabled()) {
      return;
    }
    const caseId = this.caseId();
    this.busy.set(true);
    this.hint.set('');
    this.generation++;
    try {
      const result = await action(caseId);
      if (this.caseId() === caseId) {
        this.show(result);
      }
    } catch (e) {
      if (this.caseId() === caseId) {
        this.hint.set(e instanceof QuickStartHint ? e.message : `${this.transloco.translate(errorKey)} ${serverMessage(e)}`.trim());
      }
    } finally {
      this.busy.set(false);
      this.tracking.refresh();
      if (!this.destroyed) {
        this.changed.emit();
      }
    }
  }

  private async startTimer(caseId: string): Promise<TimesheetPosition> {
    const projectName = `${this.fileNumber()} ${this.caseName()}`.trim() || this.transloco.translate('timelog.title');
    const [sheets, last] = await Promise.all([
      firstValueFrom(this.cases.timesheets(caseId, true)), firstValueFrom(this.cases.lastPositions(caseId)),
    ]);
    const running = last.find((p) => p.running);
    if (running) {
      return running; // started elsewhere in the meantime
    }

    const open = sheets.filter((s) => s.status !== 20);
    const previous = last.filter((p) => p.stopped && open.some((s) => s.id === p.timesheetId))
      .sort((a, b) => Date.parse(b.stopped) - Date.parse(a.stopped))[0];
    let sheet = previous ? open.find((s) => s.id === previous.timesheetId) : open[0];

    let rate = previous?.name ?? '';
    let activity = previous?.description ?? '';
    let templateId = '';
    if (!previous) {
      const [profile, templates] = await Promise.all([
        firstValueFrom(this.profile.getProfile()), firstValueFrom(this.config.listTemplates()),
      ]);
      const defaults = profile.settings;
      const template = templates.find((t) => t.id && t.id === defaults.defaultTimesheetTemplateId);
      const minutes = defaults.defaultTimesheetInterval ?? 0;
      const missing = [
        ...(template ? [] : ['profile.timesheet.template']),
        ...(sheet || minutes > 0 ? [] : ['profile.timesheet.interval']),
      ].map((k) => this.transloco.translate(k));
      if (!template?.id || missing.length) {
        throw this.problem(sheet ? 'noDefaultRate' : 'noProject', { missing: missing.join(', ') });
      }
      templateId = template.id;
      rate = template.name;
      activity = defaults.defaultTimesheetActivity ?? '';
      sheet ??= await firstValueFrom(this.cases.createTimesheet(caseId, {
        name: projectName, description: '', interval: minutes, limited: false, limit: 0, status: 10,
      }));
    }
    const project = sheet!;

    const allowed = await firstValueFrom(this.cases.positionTemplates(project.id, true));
    const template = allowed.find((t) => (previous ? t.name === rate : t.id === templateId));
    if (!template) {
      throw this.problem(previous ? 'lastRateNotAllowed' : 'defaultRateNotAllowed', { rate, project: project.name });
    }

    await this.tracking.offerToStopRunning(caseId);
    return firstValueFrom(this.cases.startPosition(project.id, {
      name: template.name, description: activity, unitPrice: template.unitPrice, taxRate: template.taxRate,
    }));
  }

  private problem(key: string, params: Record<string, string>): QuickStartHint {
    return new QuickStartHint(this.transloco.translate('akten.zeiten.quick.' + key, params));
  }
}
