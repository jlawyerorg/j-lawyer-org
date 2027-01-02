import { inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoService } from '@jsverse/transloco';
import { firstValueFrom, interval } from 'rxjs';
import { RunningPosition } from './case.models';
import { CasesService } from './cases.service';
import { positionData } from './timesheet.util';
import { TimesheetConfigService } from '../settings/timesheet-config.service';

/**
 * App-wide time-tracking state for the header stopwatch: keeps a live count of the current user's
 * running timers (polled + refreshed on demand) and owns the open/closed state of the cross-case
 * log dialog. Any component that starts/stops a timer should call {@link refresh} so the header
 * indicator updates immediately rather than waiting for the next poll.
 */
@Injectable({ providedIn: 'root' })
export class TimesheetTrackingService {
  private readonly cases = inject(CasesService);
  private readonly config = inject(TimesheetConfigService);
  private readonly transloco = inject(TranslocoService);

  /** Number of the current user's running timers (drives the blinking header indicator). */
  readonly runningCount = signal(0);
  /** Changes whenever timers were started, stopped or edited, here or (noticed by the poll) elsewhere. */
  readonly revision = signal(0);
  private runningKey = '';
  /** Whether the cross-case log dialog is open. */
  readonly dialogOpen = signal(false);
  /** Server setting: warn before starting a parallel recording (jlawyer.server.timesheets.parallellogswarning). */
  private readonly parallelWarnEnabled = signal(false);
  /** Server setting: how a bare number (no unit) is interpreted in manual duration entry. */
  readonly numericInput = signal<'minutes' | 'hours' | 'reject'>('minutes');

  constructor() {
    this.refresh();
    this.config.getSettings().subscribe({
      next: (s) => { this.parallelWarnEnabled.set(s.parallelLogsWarning); this.numericInput.set(s.numericInput); },
      error: () => { /* keep defaults */ },
    });
    // Fallback poll so the indicator recovers even if a refresh() call is missed (e.g. another device).
    interval(30_000).pipe(takeUntilDestroyed()).subscribe(() => this.poll());
  }

  /** Re-reads the running timers from the server, after a change made here. */
  refresh(): void {
    this.poll(true);
  }

  private poll(changed = false): void {
    this.cases.runningIds().subscribe((ids) => {
      const key = [...ids].sort().join();
      if (changed || key !== this.runningKey) {
        this.runningKey = key;
        this.revision.update((n) => n + 1);
      }
      this.runningCount.set(ids.length);
    });
  }

  /**
   * Before starting another timer: offers to stop the ones already running, like the desktop client.
   * Timers of the same case are always asked for, those of other cases only if the server setting is on.
   */
  async offerToStopRunning(caseId: string): Promise<void> {
    const running = await firstValueFrom(this.cases.runningPositions());
    const same = running.filter((r) => r.timesheet.caseId === caseId);
    const others = running.filter((r) => r.timesheet.caseId !== caseId);
    await this.stopIfConfirmed(same, 'akten.zeiten.parallelSameCase');
    if (this.parallelWarnEnabled()) {
      await this.stopIfConfirmed(others, 'akten.zeiten.parallelOtherCase');
    }
  }

  private async stopIfConfirmed(running: RunningPosition[], question: string): Promise<void> {
    const list = running.map((r) => `${r.timesheet.caseFileNumber ?? ''} ${r.timesheet.name}: ${r.position.name}`.trim()).join('\n');
    if (running.length && confirm(this.transloco.translate(question, { list }))) {
      for (const r of running) {
        await firstValueFrom(this.cases.stopPosition(r.timesheet.id, r.position.id, positionData(r.position)));
      }
    }
  }

  open(): void {
    this.dialogOpen.set(true);
    this.refresh();
  }

  close(): void {
    this.dialogOpen.set(false);
  }
}
