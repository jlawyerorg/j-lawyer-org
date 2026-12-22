import { ChangeDetectionStrategy, Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { catchError, forkJoin, map, Observable, of } from 'rxjs';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { CalendarService } from '../calendar/calendar.service';
import { CalendarEventType } from '../calendar/calendar.models';
import { CasesService, OpenMentionMessage } from './cases.service';
import { AccountEntry, CaseInvoice, CasePayment, CaseTimesheet, DueDate, InvoiceType } from './case.models';

/** One point of the pre-archival checklist. */
type CheckKey = 'calendar' | 'invoices' | 'payments' | 'timesheets' | 'escrow' | 'expenditures' | 'messages';

interface ArchivalCheck {
  key: CheckKey;
  /** True when nothing is open — shown as fulfilled, needs no decision. */
  ok: boolean;
  /** Translated one-line summary. */
  label: string;
  /** Translated question / consequence of acknowledging (only for open points). */
  hint: string;
  /** The open items (translated/plain display strings). */
  items: string[];
}

/** Timesheet status "geschlossen" (10 = open). */
const TIMESHEET_CLOSED = 20;

/**
 * Pre-archival checklist, ported from the desktop ArchivalDialog (shown when "archivierte Akte" is
 * ticked). It lists open calendar entries (Fristen/Wiedervorlagen/Termine), open turnover invoices,
 * unfinished payments, open timesheets, the unbalanced escrow ("Fremdgeld") and expenditure
 * ("Auslagen") balances of the case account and messages with open mentions. Every open point must
 * be acknowledged before "Archivieren" is enabled; points that are fine are listed as fulfilled.
 *
 * On confirm the same follow-up actions as in the desktop run: open calendar entries are marked
 * done, open timesheets closed and open mentions marked done. Invoices, payments and the account
 * balances stay unchanged. A failed action is reported but does not prevent archiving (desktop
 * behaviour): the button then continues without re-running the actions.
 */
@Component({
  selector: 'jl-archival-check-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="backdrop" (click)="cancelled.emit()"></div>
    <div class="dialog" role="dialog" aria-modal="true" aria-labelledby="arch-title">
      <header class="dh">
        <jl-icon name="archive" [size]="18" />
        <h2 id="arch-title">{{ 'akten.archival.title' | transloco }}</h2>
        <button type="button" class="x" (click)="cancelled.emit()" [attr.aria-label]="'akten.editor.cancel' | transloco">
          <jl-icon name="close" [size]="18" />
        </button>
      </header>

      <div class="db">
        @if (loading()) {
          <p class="muted">{{ 'akten.archival.checking' | transloco }}</p>
        } @else {
          <p class="intro">
            {{ (openCount() ? 'akten.archival.introOpen' : 'akten.archival.introOk') | transloco: { count: openCount() } }}
          </p>
          <ul class="checks">
            @for (c of checks(); track c.key) {
              <li class="chk" [class.ok]="c.ok" [class.acked]="!c.ok && acked().has(c.key)">
                @if (c.ok) {
                  <span class="state ok"><jl-icon name="check" [size]="15" /></span>
                  <span class="cb"><span class="cl">{{ c.label }}</span></span>
                } @else {
                  <label class="state">
                    <input type="checkbox" [checked]="acked().has(c.key)" [disabled]="running() || actionsDone()"
                           (change)="toggle(c.key)" />
                  </label>
                  <span class="cb">
                    <span class="cl">{{ c.label }}</span>
                    <span class="ch">{{ c.hint }}</span>
                    @if (c.items.length) {
                      <ul class="items">
                        @for (i of c.items; track $index) { <li>{{ i }}</li> }
                      </ul>
                    }
                  </span>
                }
              </li>
            }
          </ul>
        }
        @if (error()) { <p class="err">{{ error() }}</p> }
      </div>

      <footer class="df">
        @if (!loading() && openCount()) {
          <span class="status">{{ 'akten.archival.status' | transloco: { done: ackedCount(), total: openCount() } }}</span>
        }
        <span class="spacer"></span>
        <button type="button" class="btn" [disabled]="running()" (click)="cancelled.emit()">{{ 'akten.editor.cancel' | transloco }}</button>
        <button type="button" class="btn primary" [disabled]="!canArchive()" (click)="archive()">
          <jl-icon name="archive" [size]="15" />
          {{ (running() ? 'akten.archival.running' : 'akten.archival.archive') | transloco }}
        </button>
      </footer>
    </div>
  `,
  styles: [`
    :host { position: fixed; inset: 0; z-index: 70; display: grid; place-items: center; }
    .backdrop { position: absolute; inset: 0; background: rgba(6, 14, 22, .5); }
    .dialog {
      position: relative; width: min(600px, 95vw); max-height: 92dvh; display: flex; flex-direction: column;
      background: var(--jl-surface); color: var(--jl-ink); border: 1px solid var(--jl-line); border-radius: 14px;
      box-shadow: 0 24px 60px rgba(0,0,0,.32); overflow: hidden;
    }
    .dh { flex: none; display: flex; align-items: center; gap: 10px; padding: 14px 18px; border-bottom: 1px solid var(--jl-line); }
    .dh h2 { margin: 0; font-size: 1.05rem; font-weight: 800; flex: 1; }
    .x { display: inline-grid; place-items: center; width: 32px; height: 32px; border-radius: 8px; border: 0; background: transparent; color: var(--jl-ink-soft); cursor: pointer; }
    .x:hover { background: var(--jl-surface-alt); }
    .db { flex: 1 1 auto; min-height: 0; overflow-y: auto; padding: 14px 18px; display: flex; flex-direction: column; gap: 12px; }
    .intro { margin: 0; font-size: .88rem; color: var(--jl-ink-soft); }
    .muted { margin: 0; color: var(--jl-ink-faint); font-size: .84rem; }
    .checks { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
    .chk {
      display: flex; gap: 10px; align-items: flex-start; padding: 10px 12px; border-radius: 10px;
      border: 1px solid color-mix(in srgb, var(--jl-warning) 55%, transparent);
      background: color-mix(in srgb, var(--jl-warning) 10%, transparent);
    }
    .chk.acked { border-color: var(--jl-line-strong); background: var(--jl-surface-alt); }
    .chk.ok { border-color: var(--jl-line); background: transparent; padding: 7px 12px; }
    .state { flex: none; display: inline-grid; place-items: center; width: 20px; height: 20px; margin-top: 1px; }
    .state input { width: 16px; height: 16px; margin: 0; cursor: pointer; accent-color: var(--jl-blue); }
    .state.ok { color: var(--jl-green); }
    .cb { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
    .cl { font-size: .88rem; font-weight: 650; }
    .chk.ok .cl { font-weight: 500; color: var(--jl-ink-soft); }
    .ch { font-size: .8rem; color: var(--jl-ink-soft); }
    .items { margin: 4px 0 0; padding-left: 18px; font-size: .8rem; color: var(--jl-ink); max-height: 140px; overflow-y: auto; }
    .items li { margin: 1px 0; overflow-wrap: anywhere; }
    .err { margin: 0; color: var(--jl-red); font-size: .84rem; }
    .df { flex: none; display: flex; align-items: center; flex-wrap: wrap; gap: 10px; padding: 12px 18px; border-top: 1px solid var(--jl-line); }
    .status { font-size: .8rem; color: var(--jl-ink-faint); }
    .spacer { flex: 1; }
    .btn { font: inherit; font-size: .85rem; font-weight: 650; padding: 8px 16px; border-radius: 8px; border: 1px solid var(--jl-line-strong); background: var(--jl-surface); color: var(--jl-ink); cursor: pointer; display: inline-flex; align-items: center; gap: 6px; }
    .btn:hover:not(:disabled) { border-color: var(--jl-blue); }
    .btn:disabled { opacity: .5; cursor: default; }
    .btn.primary { background: var(--jl-blue); border-color: var(--jl-blue); color: #fff; }
  `],
})
export class ArchivalCheckDialogComponent implements OnInit {
  /** The case about to be archived. */
  readonly caseId = input.required<string>();
  /** Emitted once all open points were acknowledged and the follow-up actions ran. */
  readonly confirmed = output<void>();
  readonly cancelled = output<void>();

  private readonly cases = inject(CasesService);
  private readonly calendar = inject(CalendarService);
  private readonly transloco = inject(TranslocoService);

  protected readonly loading = signal(true);
  protected readonly running = signal(false);
  /** The follow-up actions already ran (with an error) — the button then just continues. */
  protected readonly actionsDone = signal(false);
  protected readonly error = signal('');
  protected readonly checks = signal<ArchivalCheck[]>([]);
  protected readonly acked = signal<Set<CheckKey>>(new Set());

  protected readonly openCount = computed(() => this.checks().filter((c) => !c.ok).length);
  protected readonly ackedCount = computed(() => this.checks().filter((c) => !c.ok && this.acked().has(c.key)).length);
  protected readonly canArchive = computed(() =>
    !this.loading() && !this.running() && this.ackedCount() === this.openCount());

  // The open items found by the check, kept for the follow-up actions on confirm.
  private openDue: DueDate[] = [];
  private openSheets: CaseTimesheet[] = [];
  private openMessages: OpenMentionMessage[] = [];

  ngOnInit(): void {
    const id = this.caseId();
    // A failed source yields null, so that point is shown as "could not be checked" (open).
    const safe = <T>(o: Observable<T>): Observable<T | null> => o.pipe(catchError(() => of(null)));
    forkJoin({
      due: safe(this.cases.dueDates(id)),
      invoices: safe(this.cases.invoices(id, true)),
      types: safe(this.cases.invoiceTypes()),
      payments: safe(this.cases.payments(id, true)),
      sheets: safe(this.cases.timesheets(id, true)),
      account: safe(this.cases.accountEntries(id, true)),
      messages: safe(this.cases.openMentionMessages(id)),
    }).pipe(map((r) => this.buildChecks(r))).subscribe((checks) => {
      // Points that need a decision first (as in the desktop dialog).
      this.checks.set([...checks.filter((c) => !c.ok), ...checks.filter((c) => c.ok)]);
      this.loading.set(false);
    });
  }

  private buildChecks(r: {
    due: DueDate[] | null; invoices: CaseInvoice[] | null; types: InvoiceType[] | null;
    payments: CasePayment[] | null; sheets: CaseTimesheet[] | null; account: AccountEntry[] | null;
    messages: OpenMentionMessage[] | null;
  }): ArchivalCheck[] {
    const t = (key: string, params?: Record<string, unknown>) => this.transloco.translate(`akten.archival.${key}`, params);
    const failed = (key: CheckKey): ArchivalCheck => ({ key, ok: false, label: t(`${key}.failed`), hint: t('failedHint'), items: [] });
    const counted = (key: CheckKey, n: number, items: string[]): ArchivalCheck => ({
      key, ok: n === 0, label: n === 0 ? t(`${key}.ok`) : t(`${key}.${n === 1 ? 'one' : 'many'}`, { count: n }),
      hint: n === 0 ? '' : t(`${key}.hint`), items,
    });
    const out: ArchivalCheck[] = [];

    // Calendar: every entry not marked done.
    if (r.due) {
      this.openDue = r.due.filter((d) => !d.done);
      out.push(counted('calendar', this.openDue.length,
        this.openDue.map((d) => `${this.fmtDate(d.dueDate)} – ${d.reason}`)));
    } else {
      out.push(failed('calendar'));
    }

    // Invoices: turnover-relevant ("umsatzwirksam") ones that are neither paid nor cancelled.
    if (r.invoices) {
      const turnOver = new Map((r.types ?? []).map((x) => [x.id, x.turnOver] as const));
      const open = r.invoices.filter((i) => (turnOver.get(i.invoiceTypeId) ?? true)
        && i.status !== 'bezahlt' && i.status !== 'storniert');
      out.push(counted('invoices', open.length, open.map((i) => `${i.invoiceNumber} (${i.status})`)));
    } else {
      out.push(failed('invoices'));
    }

    // Payments: neither executed nor cancelled.
    if (r.payments) {
      const open = r.payments.filter((p) => p.status !== 'ausgeführt' && p.status !== 'storniert');
      out.push(counted('payments', open.length, open.map((p) => `${p.paymentNumber} (${p.status})`)));
    } else {
      out.push(failed('payments'));
    }

    // Timesheets still open.
    if (r.sheets) {
      this.openSheets = r.sheets.filter((s) => s.status !== TIMESHEET_CLOSED);
      out.push(counted('timesheets', this.openSheets.length, this.openSheets.map((s) => s.name)));
    } else {
      out.push(failed('timesheets'));
    }

    // Case account balances: escrow (Fremdgeld) and expenditures (Auslagen) must net to zero.
    if (r.account) {
      const cents = (v: number) => Math.round(v * 100);
      const escrow = cents(r.account.reduce((s, e) => s + e.escrowIn - e.escrowOut, 0));
      const exp = cents(r.account.reduce((s, e) => s + e.expendituresIn - e.expendituresOut, 0));
      out.push({ key: 'escrow', ok: escrow === 0, label: t(escrow === 0 ? 'escrow.ok' : 'escrow.open'),
        hint: escrow === 0 ? '' : t('escrow.hint', { balance: this.fmtMoney(escrow / 100) }), items: [] });
      out.push({ key: 'expenditures', ok: exp === 0, label: t(exp === 0 ? 'expenditures.ok' : 'expenditures.open'),
        hint: exp === 0 ? '' : t('expenditures.hint', { balance: this.fmtMoney(exp / 100) }), items: [] });
    } else {
      out.push(failed('escrow'));
    }

    // Messages with open mentions.
    if (r.messages) {
      this.openMessages = r.messages;
      out.push(counted('messages', r.messages.length,
        r.messages.map((m) => `${this.fmtDateTime(m.sent)} ${m.sender}: ${m.content}`)));
    } else {
      out.push(failed('messages'));
    }
    return out;
  }

  protected toggle(key: CheckKey): void {
    this.acked.update((cur) => {
      const next = new Set(cur);
      if (next.has(key)) { next.delete(key); } else { next.add(key); }
      return next;
    });
  }

  /** Runs the follow-up actions (close calendar entries / timesheets, mark mentions done), then confirms. */
  protected archive(): void {
    if (!this.canArchive()) {
      return;
    }
    if (this.actionsDone()) {
      this.confirmed.emit();
      return;
    }
    const id = this.caseId();
    const calls: Observable<boolean>[] = [];
    const ok = (o: Observable<unknown>) => o.pipe(map(() => true), catchError(() => of(false)));
    for (const d of this.openDue) {
      const begin = d.dueDate ? new Date(d.dueDate).getTime() : Date.now();
      calls.push(ok(this.calendar.save({
        id: d.id, caseId: id, calendar: d.calendarId,
        type: (d.restType.toLowerCase() as CalendarEventType) || 'followup',
        summary: d.reason, description: d.description, location: d.location, assignee: d.assignee,
        begin, end: d.endDate ? new Date(d.endDate).getTime() : begin,
        reminderMinutes: d.reminderMinutes, done: true,
      })));
    }
    for (const s of this.openSheets) {
      calls.push(ok(this.cases.updateTimesheet(s.id, {
        id: s.id, name: s.name, description: s.description, interval: s.interval,
        limited: s.limited, limit: s.limit, status: TIMESHEET_CLOSED,
      })));
    }
    for (const m of this.openMessages) {
      for (const mentionId of m.openMentionIds) {
        calls.push(ok(this.cases.markMentionDone(mentionId)));
      }
    }
    if (!calls.length) {
      this.confirmed.emit();
      return;
    }
    this.running.set(true);
    this.error.set('');
    forkJoin(calls).subscribe((results) => {
      this.running.set(false);
      if (results.every((x) => x)) {
        this.confirmed.emit();
      } else {
        this.actionsDone.set(true);
        this.error.set(this.transloco.translate('akten.archival.actionFailed'));
      }
    });
  }

  private fmtDate(iso: string): string {
    const d = iso ? new Date(iso) : null;
    return d && !isNaN(d.getTime())
      ? new Intl.DateTimeFormat(this.transloco.getActiveLang(), { dateStyle: 'medium' }).format(d) : '—';
  }

  private fmtDateTime(iso: string): string {
    const d = iso ? new Date(iso) : null;
    return d && !isNaN(d.getTime())
      ? new Intl.DateTimeFormat(this.transloco.getActiveLang(), { dateStyle: 'medium', timeStyle: 'short' }).format(d) : '';
  }

  private fmtMoney(v: number): string {
    return new Intl.NumberFormat(this.transloco.getActiveLang(), { style: 'currency', currency: 'EUR' }).format(v);
  }
}
