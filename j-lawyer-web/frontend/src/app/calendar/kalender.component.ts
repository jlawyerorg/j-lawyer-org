import { ChangeDetectionStrategy, Component, computed, HostListener, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { LanguageService } from '../core/language.service';
import { CalendarService } from './calendar.service';
import { EventEditorComponent } from './event-editor.component';
import { CalendarEvent, CalendarFilter, CalendarView, EventDraft } from './calendar.models';
import { addDays, sameDay, startOfDay, startOfMonth, startOfWeekMon } from './calendar.dates';
import { LINKED_DOCS_TOOLTIP_MAX, linkedDocsTooltip } from './linked-documents.util';

/** One agenda day with preformatted labels (recomputed on language change). */
interface AgendaDay {
  key: string;
  label: string;
  isToday: boolean;
  rows: { ev: CalendarEvent; time: string }[];
}

/** A timed event positioned inside a day/week time-grid column. */
interface GridEvent {
  ev: CalendarEvent;
  time: string;
  top: number;
  height: number;
  lane: number;
  lanes: number;
}

/** One column of the day/week time grid. */
interface GridColumn {
  key: string;
  date: Date;
  weekday: string;
  dayLabel: string;
  isToday: boolean;
  allDay: CalendarEvent[];
  timed: GridEvent[];
}

/** One cell of the month grid. */
interface MonthCell {
  key: string;
  /** Local midnight of the cell's day (for click-to-create / jump-to-day). */
  date: Date;
  dayNum: number;
  inMonth: boolean;
  isToday: boolean;
  events: { ev: CalendarEvent; time: string }[];
}

const DAY_START = 7; // first hour shown in the time grid
const DAY_END = 21; // last hour boundary shown (exclusive slot end)
const HOUR_PX = 46;

/**
 * Kalender module — the caller's appointments (Termine), deadlines (Fristen) and follow-ups
 * (Wiedervorlagen), ACL-restricted (GET /v8/calendar/events). Beside the agenda list it offers
 * day / week / month sheet layouts. The active view drives the fetched date range in
 * CalendarService; type filter chips and an "open only" toggle apply to every layout.
 */
@Component({
  selector: 'jl-kalender',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, RouterLink, EventEditorComponent],
  template: `
    <section class="cal">
      <header class="cal-head">
        <div class="nav">
          <button type="button" class="ico" (click)="cal.shift(-1)" [attr.aria-label]="'kalender.prev' | transloco">‹</button>
          <h1>{{ rangeLabel() }}</h1>
          <button type="button" class="ico" (click)="cal.shift(1)" [attr.aria-label]="'kalender.next' | transloco">›</button>
          <button type="button" class="today" (click)="cal.goToday()">{{ 'kalender.today' | transloco }}</button>
        </div>
        <div class="head-right">
          <div class="views" role="tablist">
            @for (v of views; track v) {
              <button type="button" class="vbtn" [class.on]="cal.view() === v" (click)="cal.setView(v)">
                {{ 'kalender.view.' + v | transloco }}
              </button>
            }
          </div>
          <label class="toggle">
            <input type="checkbox" [checked]="cal.openOnly()" (change)="cal.setOpenOnly($any($event.target).checked)" />
            {{ 'kalender.openOnly' | transloco }}
          </label>
          <span class="count">{{ countLabel() }}</span>
          <button type="button" class="new-btn" (click)="openCreate()">
            <jl-icon name="plus" [size]="15" /> {{ 'kalender.new' | transloco }}
          </button>
        </div>
      </header>

      <div class="filters" role="tablist">
        @for (f of filters; track f) {
          <button type="button" class="chip" [class.on]="cal.filter() === f" (click)="cal.setFilter(f)">
            {{ 'kalender.filter.' + f | transloco }}
          </button>
        }
      </div>

      @if (cal.loading()) {
        <p class="muted pad">{{ 'kalender.loading' | transloco }}</p>
      } @else if (cal.error()) {
        <p class="pad">
          {{ 'kalender.error' | transloco }}
          <button type="button" class="btn-retry" (click)="cal.reload()">{{ 'kalender.retry' | transloco }}</button>
        </p>
      } @else {
        @switch (cal.view()) {
          @case ('agenda') {
            <div class="agenda">
              @for (d of days(); track d.key) {
                <div class="day">
                  <div class="day-h" [class.today]="d.isToday">
                    <span class="dl">{{ d.label }}</span>
                    @if (d.isToday) { <span class="badge-today">{{ 'kalender.todayTag' | transloco }}</span> }
                  </div>
                  @for (r of d.rows; track r.ev.id) {
                    <div class="ev" [class.done]="r.ev.done">
                      <span class="etime">
                        @if (r.time) { {{ r.time }} } @else { <span class="allday">{{ 'kalender.allDay' | transloco }}</span> }
                      </span>
                      <span class="bar" [class]="r.ev.type" [style.background]="r.ev.color || null"
                            [title]="r.ev.calendarName || null"></span>
                      <span class="ebody">
                        <span class="etop">
                          <span class="pill" [class]="r.ev.type">{{ 'kalender.type.' + r.ev.type | transloco }}</span>
                          <span class="esum">{{ r.ev.summary || ('kalender.noSummary' | transloco) }}</span>
                          @if (r.ev.documents.length) {
                            <span class="edocs" [title]="docsTitle(r.ev.documents, 'kalender.docs.more' | transloco: { n: r.ev.documents.length - docsMax })"
                                  [attr.aria-label]="'kalender.docs.aria' | transloco: { n: r.ev.documents.length }">
                              <jl-icon name="paperclip" [size]="13" />
                            </span>
                          }
                          @if (r.ev.done) { <jl-icon name="check" [size]="14" /> }
                        </span>
                        <span class="emeta">
                          @if (r.ev.caseFileNumber) {
                            @if (r.ev.caseId) {
                              <a class="ecase link" [routerLink]="['/cases', r.ev.caseId]">{{ r.ev.caseFileNumber }} · {{ r.ev.caseName }}</a>
                            } @else {
                              <span class="ecase">{{ r.ev.caseFileNumber }} · {{ r.ev.caseName }}</span>
                            }
                          }
                          @if (r.ev.location) { <span class="eloc"><jl-icon name="pin" [size]="12" /> {{ r.ev.location }}</span> }
                          @if (r.ev.assignee) { <span class="eass">{{ r.ev.assignee }}</span> }
                        </span>
                      </span>
                      <span class="eactions">
                        <button type="button" class="ea" [class.on]="r.ev.done" [disabled]="cal.saving()"
                                (click)="cal.toggleDone(r.ev)"
                                [title]="(r.ev.done ? 'kalender.markOpen' : 'kalender.markDone') | transloco">
                          <jl-icon name="check" [size]="15" />
                        </button>
                        <button type="button" class="ea" (click)="openEdit(r.ev)" [title]="'kalender.edit' | transloco">
                          <jl-icon name="edit" [size]="15" />
                        </button>
                      </span>
                    </div>
                  }
                </div>
              } @empty {
                <p class="muted pad">{{ 'kalender.empty' | transloco }}</p>
              }
            </div>
          }

          @case ('month') {
            <div class="month">
              <div class="wk-head">
                @for (w of weekdayHeaders(); track w) { <span>{{ w }}</span> }
              </div>
              <div class="month-grid">
                @for (cell of monthCells(); track cell.key) {
                  <div class="mcell" [class.out]="!cell.inMonth" [class.today]="cell.isToday"
                       (click)="createOnDay(cell)" [title]="'kalender.newOnDay' | transloco">
                    <span class="mday">{{ cell.dayNum }}</span>
                    @for (r of cell.events.slice(0, 3); track r.ev.id) {
                      <button type="button" class="mchip" [class]="r.ev.type" [class.done]="r.ev.done"
                              [style.background]="r.ev.color ? tint(r.ev.color) : null"
                              (click)="$event.stopPropagation(); openEdit(r.ev)" [title]="'kalender.edit' | transloco">
                        <span class="mdot" [style.background]="r.ev.color || null"></span>
                        @if (r.ev.documents.length) {
                          <span class="mdocs" [title]="docsTitle(r.ev.documents, 'kalender.docs.more' | transloco: { n: r.ev.documents.length - docsMax })"
                                [attr.aria-label]="'kalender.docs.aria' | transloco: { n: r.ev.documents.length }">
                            <jl-icon name="paperclip" [size]="11" />
                          </span>
                        }{{ r.time }}{{ r.ev.summary || ('kalender.noSummary' | transloco) }}
                      </button>
                    }
                    @if (cell.events.length > 3) {
                      <button type="button" class="mmore" (click)="$event.stopPropagation(); cal.goToDay(cell.date)">{{ 'kalender.more' | transloco: { n: cell.events.length - 3 } }}</button>
                    }
                  </div>
                }
              </div>
            </div>
          }

          @default {
            <div class="timegrid" [class.week]="cal.view() === 'week'">
              <div class="tg-headrow">
                <span class="tg-gutter"></span>
                <div class="tg-cols">
                  @for (col of gridDays(); track col.key) {
                    <div class="tg-colhead" [class.today]="col.isToday">
                      <span class="ch-wd">{{ col.weekday }}</span>
                      <span class="ch-d">{{ col.dayLabel }}</span>
                    </div>
                  }
                </div>
              </div>
              <div class="tg-alldayrow">
                <span class="tg-gutter">{{ 'kalender.allDay' | transloco }}</span>
                <div class="tg-cols">
                  @for (col of gridDays(); track col.key) {
                    <div class="tg-allday">
                      @for (ev of col.allDay; track ev.id) {
                        <button type="button" class="mchip" [class]="ev.type" [class.done]="ev.done"
                                [style.background]="ev.color ? tint(ev.color) : null"
                                (click)="openEdit(ev)" [title]="'kalender.edit' | transloco">
                          <span class="mdot" [style.background]="ev.color || null"></span>
                          @if (ev.documents.length) {
                            <span class="mdocs" [title]="docsTitle(ev.documents, 'kalender.docs.more' | transloco: { n: ev.documents.length - docsMax })"
                                  [attr.aria-label]="'kalender.docs.aria' | transloco: { n: ev.documents.length }">
                              <jl-icon name="paperclip" [size]="11" />
                            </span>
                          }{{ ev.summary || ('kalender.noSummary' | transloco) }}
                        </button>
                      }
                    </div>
                  }
                </div>
              </div>
              <div class="tg-scroll">
                <div class="tg-body">
                  <div class="tg-hours">
                    @for (h of hours; track h) {
                      <div class="tg-hour" [style.height.px]="hourPx"><span>{{ hourLabel(h) }}</span></div>
                    }
                  </div>
                  <div class="tg-cols">
                    @for (col of gridDays(); track col.key) {
                      <div class="tg-col" (mousedown)="dragStart($event, col)">
                        @for (h of hours; track h) { <div class="tg-hline" [style.height.px]="hourPx"></div> }
                        @if (dragBox(); as db) {
                          @if (db.key === col.key) {
                            <div class="drag-sel" [style.top.px]="db.top" [style.height.px]="db.height"></div>
                          }
                        }
                        @for (ge of col.timed; track ge.ev.id) {
                          <div class="tev" [class]="ge.ev.type" [class.done]="ge.ev.done"
                               [class.dragging]="moveState()?.id === ge.ev.id"
                               [title]="'kalender.edit' | transloco"
                               (mousedown)="eventDragStart($event, ge.ev)"
                               [style.background]="ge.ev.color || null"
                               [style.border-color]="ge.ev.color ? darken(ge.ev.color) : null"
                               [style.color]="ge.ev.color ? contrastOn(ge.ev.color) : null"
                               [style.top.px]="ge.top" [style.height.px]="ge.height"
                               [style.left.%]="ge.lane * (100 / ge.lanes)" [style.width.%]="100 / ge.lanes"
                               [style.transform]="moveState()?.id === ge.ev.id ? 'translate(' + moveState()!.dx + 'px,' + moveState()!.dy + 'px)' : null">
                            <span class="tev-t">{{ moveState()?.id === ge.ev.id && moveState()!.timeLabel ? moveState()!.timeLabel : ge.time }}</span>
                            <span class="tev-s">
                              @if (ge.ev.documents.length) {
                                <span class="tdocs" [title]="docsTitle(ge.ev.documents, 'kalender.docs.more' | transloco: { n: ge.ev.documents.length - docsMax })"
                                      [attr.aria-label]="'kalender.docs.aria' | transloco: { n: ge.ev.documents.length }">
                                  <jl-icon name="paperclip" [size]="11" />
                                </span>
                              }
                              {{ ge.ev.summary || ('kalender.noSummary' | transloco) }}
                            </span>
                          </div>
                        }
                      </div>
                    }
                  </div>
                </div>
              </div>
            </div>
          }
        }
      }
    </section>

    @if (editing(); as ed) {
      <jl-event-editor [event]="ed.event" [presetBegin]="ed.begin" [presetEnd]="ed.end" [presetTimed]="ed.timed"
                       (save)="onSave($event)" (remove)="onDelete($event)" (close)="closeEditor()"
                       (openCase)="onOpenCase($event)" />
    }
  `,
  styleUrl: './kalender.component.css',
})
export class KalenderComponent {
  protected readonly cal = inject(CalendarService);
  private readonly lang = inject(LanguageService).current;
  private readonly router = inject(Router);

  protected readonly filters: CalendarFilter[] = ['all', 'event', 'respite', 'followup'];
  protected readonly views: CalendarView[] = ['agenda', 'day', 'week', 'month'];
  private readonly todayKey = signal(isoDayKey(new Date()));

  /** Max. linked-document names in the paperclip tooltip (the rest is summarised as "… and n more"). */
  protected readonly docsMax = LINKED_DOCS_TOOLTIP_MAX;

  protected readonly hours = Array.from({ length: DAY_END - DAY_START }, (_, i) => DAY_START + i);
  protected readonly hourPx = HOUR_PX;

  protected readonly countLabel = computed(() => String(this.cal.events().length));

  /** Locale-aware HH:mm formatter for the live drag start-time label. */
  private readonly moveTimeFmt = computed(() => new Intl.DateTimeFormat(this.lang(), { hour: '2-digit', minute: '2-digit' }));

  /** The header label, adapted to the active view (month, week range or full day). */
  protected readonly rangeLabel = computed(() => {
    const locale = this.lang();
    const a = this.cal.anchor();
    switch (this.cal.view()) {
      case 'day':
        return new Intl.DateTimeFormat(locale, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }).format(a);
      case 'week': {
        const s = startOfWeekMon(a);
        const e = addDays(s, 6);
        const dm = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' });
        const dmy = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', year: 'numeric' });
        return `${dm.format(s)} – ${dmy.format(e)}`;
      }
      default: // agenda + month
        return new Intl.DateTimeFormat(locale, { month: 'long', year: 'numeric' }).format(a);
    }
  });

  /** Localized Mon–Sun short weekday headers for the month grid. */
  protected readonly weekdayHeaders = computed(() => {
    const fmt = new Intl.DateTimeFormat(this.lang(), { weekday: 'short' });
    const monday = startOfWeekMon(new Date(2024, 0, 1)); // any reference week
    return Array.from({ length: 7 }, (_, i) => fmt.format(addDays(monday, i)));
  });

  /** Agenda: groups the events into days with locale-formatted labels. */
  protected readonly days = computed<AgendaDay[]>(() => {
    const locale = this.lang();
    const today = this.todayKey();
    const dayFmt = new Intl.DateTimeFormat(locale, { weekday: 'long', day: '2-digit', month: 'long' });
    const timeFmt = new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit' });

    const groups = new Map<string, AgendaDay>();
    for (const ev of this.cal.events()) {
      const key = isoDayKey(ev.begin);
      let group = groups.get(key);
      if (!group) {
        group = { key, label: dayFmt.format(ev.begin), isToday: key === today, rows: [] };
        groups.set(key, group);
      }
      group.rows.push({ ev, time: ev.timed ? timeFmt.format(ev.begin) : '' });
    }
    return [...groups.values()];
  });

  /** Day/week time-grid columns (1 for day, 7 for week), each with all-day + positioned timed events. */
  protected readonly gridDays = computed<GridColumn[]>(() => {
    const locale = this.lang();
    const today = new Date();
    const wdFmt = new Intl.DateTimeFormat(locale, { weekday: 'short' });
    const dFmt = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' });
    const timeFmt = new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit' });

    const anchor = this.cal.anchor();
    const dates = this.cal.view() === 'day'
      ? [startOfDay(anchor)]
      : Array.from({ length: 7 }, (_, i) => addDays(startOfWeekMon(anchor), i));

    return dates.map((date) => {
      const dayEvents = this.cal.events().filter((e) => sameDay(e.begin, date));
      const allDay = dayEvents.filter((e) => !e.timed);
      const timed = layoutTimed(dayEvents.filter((e) => e.timed), timeFmt);
      return {
        key: isoDayKey(date),
        date,
        weekday: wdFmt.format(date),
        dayLabel: dFmt.format(date),
        isToday: sameDay(date, today),
        allDay,
        timed,
      };
    });
  });

  /** Month grid cells (6 weeks × 7 days from the Monday on/before the 1st). */
  protected readonly monthCells = computed<MonthCell[]>(() => {
    const locale = this.lang();
    const timeFmt = new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit' });
    const today = new Date();
    const anchorMonth = startOfMonth(this.cal.anchor()).getMonth();
    const start = startOfWeekMon(startOfMonth(this.cal.anchor()));

    // Bucket events by local day for O(1) lookup per cell.
    const byDay = new Map<string, CalendarEvent[]>();
    for (const ev of this.cal.events()) {
      const key = isoDayKey(ev.begin);
      (byDay.get(key) ?? byDay.set(key, []).get(key)!).push(ev);
    }

    return Array.from({ length: 42 }, (_, i) => {
      const date = addDays(start, i);
      const key = isoDayKey(date);
      const events = (byDay.get(key) ?? []).map((ev) => ({ ev, time: ev.timed ? timeFmt.format(ev.begin) + ' ' : '' }));
      return {
        key,
        date: startOfDay(date),
        dayNum: date.getDate(),
        inMonth: date.getMonth() === anchorMonth,
        isToday: sameDay(date, today),
        events,
      };
    });
  });

  /** Tooltip listing the names of an entry's linked documents (see {@link linkedDocsTooltip}). */
  protected docsTitle(docs: CalendarEvent['documents'], moreLabel: string): string {
    return linkedDocsTooltip(docs, moreLabel);
  }

  protected hourLabel(h: number): string {
    return `${String(h).padStart(2, '0')}:00`;
  }

  /** A faint tint of the calendar colour for chip backgrounds (month/all-day). */
  protected tint(hex: string): string {
    return `color-mix(in srgb, ${hex} 16%, transparent)`;
  }

  /** A darker shade of the calendar colour for the time-grid block border. */
  protected darken(hex: string): string {
    return `color-mix(in srgb, ${hex} 65%, #000)`;
  }

  /**
   * Readable foreground (black or white) for a given "#rrggbb" background, by perceived
   * luminance, so a light calendar colour never renders unreadable white text on the time grid.
   */
  protected contrastOn(hex: string): string {
    const m = /^#?([0-9a-f]{6})$/i.exec(hex);
    if (!m) { return '#fff'; }
    const n = parseInt(m[1], 16);
    const r = (n >> 16) & 0xff, g = (n >> 8) & 0xff, b = n & 0xff;
    return 0.299 * r + 0.587 * g + 0.114 * b > 150 ? '#16232e' : '#fff';
  }

  /**
   * Editor state: null = closed. `event` is the entry to edit (null when creating); `begin`/`end`
   * preselect the time range (from a grid drag), `timed` prefers an appointment calendar.
   */
  protected readonly editing = signal<{
    event: CalendarEvent | null; begin: Date | null; end: Date | null; timed: boolean;
  } | null>(null);

  constructor() {
    this.cal.reload();
    this.cal.loadCalendars();
  }

  protected openCreate(): void {
    this.editing.set({ event: null, begin: startOfDay(this.cal.anchor()), end: null, timed: false });
  }

  /** Click on an empty day cell in the month grid: create an all-day entry on that day. */
  protected createOnDay(cell: MonthCell): void {
    this.editing.set({ event: null, begin: cell.date, end: null, timed: false });
  }

  protected openEdit(ev: CalendarEvent): void {
    this.editing.set({ event: ev, begin: ev.begin, end: ev.end, timed: ev.timed });
  }

  /** Jumps from the (open) editor to the owning case, closing the dialog first. */
  protected onOpenCase(caseId: string): void {
    this.closeEditor();
    this.router.navigate(['/cases', caseId]);
  }

  protected closeEditor(): void {
    this.editing.set(null);
  }

  protected onSave(draft: EventDraft): void {
    this.cal.save(draft).subscribe({
      next: () => this.closeEditor(),
      // On failure keep the dialog open so the user can retry; cal.saving() is already reset.
      error: () => undefined,
    });
  }

  protected onDelete(id: string): void {
    this.cal.remove(id).subscribe({
      next: () => this.closeEditor(),
      error: () => undefined,
    });
  }

  // ---- Drag on the day/week time grid ----------------------------------------------------------
  // Two gestures share the document mouse listeners:
  //  * drag on empty grid  -> select a time range and open the create dialog (dragState/dragBox)
  //  * drag on an event     -> reschedule it in time (and across days in week view); a drag below
  //    the click threshold is treated as a click that opens the editor (moveState/moveCtx)
  // Times snap to 15-minute steps.

  /** Active create-drag: the column key/date plus the start/current y (px, relative to the column top). */
  private readonly dragState = signal<{ key: string; date: Date; y0: number; y1: number } | null>(null);
  /** clientY of the dragged column's top edge, captured on mousedown. */
  private dragColTop = 0;

  /**
   * Active event-move drag (reactive part): the snapped x/y offset in px so the block follows into
   * the target day/time, the live target start-time label, and whether the threshold was passed.
   */
  protected readonly moveState = signal<{ id: string; dx: number; dy: number; timeLabel: string; moved: boolean } | null>(null);
  /** Immutable context of the current event-move drag (geometry captured at mousedown). */
  private moveCtx: {
    ev: CalendarEvent; startClientY: number; startClientX: number; originLeft: number;
    colRects: { date: Date; left: number; right: number }[];
  } | null = null;

  /** The selection rectangle (px) for the column currently being create-dragged, or null. */
  protected readonly dragBox = computed(() => {
    const s = this.dragState();
    if (!s) {
      return null;
    }
    return { key: s.key, top: Math.min(s.y0, s.y1), height: Math.abs(s.y1 - s.y0) };
  });

  private gridHeightPx(): number {
    return this.hours.length * this.hourPx;
  }

  protected dragStart(ev: MouseEvent, col: GridColumn): void {
    // Left button only; ignore drags that begin on an existing event (that starts a move instead).
    if (ev.button !== 0 || (ev.target as HTMLElement).closest('.tev')) {
      return;
    }
    const rect = (ev.currentTarget as HTMLElement).getBoundingClientRect();
    this.dragColTop = rect.top;
    const y = clamp(ev.clientY - rect.top, 0, this.gridHeightPx());
    this.dragState.set({ key: col.key, date: col.date, y0: y, y1: y });
    ev.preventDefault();
  }

  /** Begins a reschedule drag on a timed event (or, if it stays still, a click that opens it). */
  protected eventDragStart(ev: MouseEvent, calEv: CalendarEvent): void {
    if (ev.button !== 0) {
      return;
    }
    const tev = ev.currentTarget as HTMLElement;
    const colsEl = tev.closest('.tg-cols') as HTMLElement | null;
    if (!colsEl) {
      return;
    }
    const cols = Array.from(colsEl.querySelectorAll(':scope > .tg-col')) as HTMLElement[];
    const days = this.gridDays();
    const colRects = cols.map((c, i) => {
      const r = c.getBoundingClientRect();
      return { date: days[i]?.date ?? calEv.begin, left: r.left, right: r.right };
    });
    const origin = colRects.find((c) => ev.clientX >= c.left && ev.clientX <= c.right);
    this.moveCtx = {
      ev: calEv, startClientY: ev.clientY, startClientX: ev.clientX,
      originLeft: origin?.left ?? colRects[0]?.left ?? ev.clientX, colRects,
    };
    this.moveState.set({ id: calEv.id, dx: 0, dy: 0, timeLabel: '', moved: false });
    ev.preventDefault();
    ev.stopPropagation(); // do not also start a create-drag on the underlying column
  }

  /**
   * Derives the current move offsets and target from a pointer position: time snapped to 15 min
   * (vertical), the day column under the pointer (horizontal), the resulting begin/end instants and
   * a formatted target start-time label. Shared by the live preview and the final save so they agree.
   */
  private computeMove(clientX: number, clientY: number): {
    dx: number; dy: number; deltaMin: number; deltaDays: number; begin: number; end: number; timeLabel: string;
  } {
    const ctx = this.moveCtx!;
    const deltaMin = Math.round(((clientY - ctx.startClientY) / this.hourPx) * 60 / 15) * 15;
    const targetCol = ctx.colRects.find((c) => clientX >= c.left && clientX <= c.right);
    const deltaDays = targetCol ? daysBetween(ctx.ev.begin, targetCol.date) : 0;
    const shiftMs = deltaDays * 86_400_000 + deltaMin * 60_000;
    const begin = ctx.ev.begin.getTime() + shiftMs;
    const end = (ctx.ev.end ? ctx.ev.end.getTime() : ctx.ev.begin.getTime() + 3_600_000) + shiftMs;
    return {
      dx: targetCol ? targetCol.left - ctx.originLeft : 0,
      dy: (deltaMin / 60) * this.hourPx,
      deltaMin, deltaDays, begin, end,
      timeLabel: this.moveTimeFmt().format(new Date(begin)),
    };
  }

  @HostListener('document:mousemove', ['$event'])
  protected onDragMove(ev: MouseEvent): void {
    if (this.moveCtx) {
      const rawMoved = Math.abs(ev.clientY - this.moveCtx.startClientY) > 4 || Math.abs(ev.clientX - this.moveCtx.startClientX) > 4;
      const m = this.computeMove(ev.clientX, ev.clientY);
      this.moveState.set({ id: this.moveCtx.ev.id, dx: m.dx, dy: m.dy, timeLabel: rawMoved ? m.timeLabel : '', moved: rawMoved });
      return;
    }
    const s = this.dragState();
    if (!s) {
      return;
    }
    const y = clamp(ev.clientY - this.dragColTop, 0, this.gridHeightPx());
    this.dragState.set({ ...s, y1: y });
  }

  @HostListener('document:mouseup', ['$event'])
  protected onDragEnd(ev: MouseEvent): void {
    if (this.moveCtx) {
      this.finishMove(ev);
      return;
    }
    const s = this.dragState();
    this.dragState.set(null);
    if (!s) {
      return;
    }
    // A plain click (no meaningful drag) creates a default 60-minute entry at that time;
    // a real drag creates an entry spanning the selected range.
    const click = Math.abs(s.y1 - s.y0) < 6;
    const startMin = this.yToMinutes(click ? s.y0 : Math.min(s.y0, s.y1));
    const endMin = click
      ? startMin + 60
      : Math.max(this.yToMinutes(Math.max(s.y0, s.y1)), startMin + 15);
    this.editing.set({
      event: null,
      begin: atMinutes(s.date, startMin),
      end: atMinutes(s.date, endMin),
      timed: true,
    });
  }

  /** Completes an event-move drag: a still drag opens the editor, a real drag reschedules the entry. */
  private finishMove(ev: MouseEvent): void {
    const ctx = this.moveCtx!;
    const st = this.moveState();
    const m = this.computeMove(ev.clientX, ev.clientY);
    this.moveCtx = null;
    this.moveState.set(null);
    if (!st || !st.moved) {
      this.openEdit(ctx.ev); // below threshold — treat as a click
      return;
    }
    if (m.deltaMin === 0 && m.deltaDays === 0) {
      return; // no net change
    }
    this.cal.reschedule(ctx.ev, m.begin, m.end);
  }

  /** Converts a y offset (px from the grid top) to minutes-of-day, snapped to 15-minute steps. */
  private yToMinutes(y: number): number {
    const winStart = DAY_START * 60;
    const raw = winStart + (y / this.hourPx) * 60;
    return Math.round(raw / 15) * 15;
  }
}

/** Clamps n to [lo, hi]. */
function clamp(n: number, lo: number, hi: number): number {
  return Math.max(lo, Math.min(hi, n));
}

/** A Date on the given day at the given minutes-of-day (local). */
function atMinutes(day: Date, minutes: number): Date {
  const d = new Date(day.getFullYear(), day.getMonth(), day.getDate());
  d.setMinutes(minutes);
  return d;
}

/** Whole-day difference (target - from), ignoring the time of day. */
function daysBetween(from: Date, target: Date): number {
  const a = new Date(from.getFullYear(), from.getMonth(), from.getDate()).getTime();
  const b = new Date(target.getFullYear(), target.getMonth(), target.getDate()).getTime();
  return Math.round((b - a) / 86_400_000);
}

/** Local yyyy-MM-dd key used to group and match "today". */
function isoDayKey(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

/**
 * Positions timed events in a day column and splits overlapping ones into side-by-side lanes
 * (greedy interval partitioning). Times outside the visible window are clamped into it.
 */
function layoutTimed(events: CalendarEvent[], timeFmt: Intl.DateTimeFormat): GridEvent[] {
  const sorted = [...events].sort((a, b) => a.begin.getTime() - b.begin.getTime());
  const laneEnds: number[] = []; // end epoch per lane
  const withLane = sorted.map((ev) => {
    const s = ev.begin.getTime();
    const e = ev.end ? ev.end.getTime() : s + 3_600_000;
    let lane = laneEnds.findIndex((end) => end <= s);
    if (lane === -1) {
      lane = laneEnds.length;
      laneEnds.push(e);
    } else {
      laneEnds[lane] = e;
    }
    return { ev, lane };
  });
  const lanes = Math.max(1, laneEnds.length);

  const winStart = DAY_START * 60;
  const winEnd = DAY_END * 60;
  return withLane.map(({ ev, lane }) => {
    const startMin = ev.begin.getHours() * 60 + ev.begin.getMinutes();
    const endMin = ev.end ? ev.end.getHours() * 60 + ev.end.getMinutes() : startMin + 60;
    const top = Math.max(startMin, winStart);
    const bottom = Math.min(Math.max(endMin, top + 30), winEnd);
    return {
      ev,
      time: timeFmt.format(ev.begin),
      top: ((top - winStart) / 60) * HOUR_PX,
      height: ((bottom - top) / 60) * HOUR_PX,
      lane,
      lanes,
    };
  });
}
