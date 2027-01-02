import { HttpClient } from '@angular/common/http';
import { computed, effect, inject, Injectable, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { fromEvent, interval, Observable, tap } from 'rxjs';
import { API_ROOT } from '../core/api';
import { AuthService } from '../core/auth/auth.service';
import { BeaService } from '../bea/bea.service';
import { CalendarEvent } from '../calendar/calendar.models';
import { CalendarService } from '../calendar/calendar.service';
import { addDays } from '../calendar/calendar.dates';
import { EmailService } from '../communication/email.service';
import { DropscanService } from '../scans/dropscan.service';
import { isReminderDue, parseDismissed, reminderKey } from './reminder.util';

/** An open mention of the current user in an instant message (RestfulOpenMentionV8). */
export interface OpenMention {
  id: string;
  messageId: string;
  sender: string;
  content: string;
  sent: number | null;
  caseId: string | null;
  caseFileNumber: string | null;
  caseName: string | null;
}

export type SystemStatus = 'normal' | 'warning' | 'error';

/** Wire shape of GET /v8/notifications; a part the server could not determine is null. */
interface NotificationsDto {
  inboxUnread: Record<string, number> | null;
  openMentions: OpenMention[] | null;
  systemStatus: SystemStatus | null;
}

const POLL_MS = 60_000;
/** beA and Dropscan are external services — polled as rarely as the desktop client does for beA. */
const EXTERNAL_POLL_MS = 585_000;
const DISMISSED_PREFIX = 'jl.reminders.dismissed.';

/**
 * Live counters and appointment reminders of the shell (desktop: module bar indicators, system
 * status and ReminderNotificationTimerTask). Polls while a user is signed in; a failed poll keeps
 * the values shown so far.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly calendar = inject(CalendarService);
  private readonly email = inject(EmailService);
  private readonly bea = inject(BeaService);
  private readonly dropscan = inject(DropscanService);

  private readonly polledInbox = signal<Record<string, number> | null>(null);
  private readonly _mentions = signal<OpenMention[]>([]);
  private readonly _mentionsState = signal<'loading' | 'ready' | 'error'>('loading');
  private readonly _completed = signal<ReadonlySet<string>>(new Set());
  private readonly _systemStatus = signal<SystemStatus>('normal');
  private readonly _scansNew = signal<number | null>(null);
  private readonly _reminders = signal<CalendarEvent[]>([]);
  /** Cleared when Dropscan is not usable for the user, so it is not asked again and again. */
  private scansAvailable = true;

  readonly mentions = this._mentions.asReadonly();
  /** Whether {@link mentions} could be loaded; 'error' only if they never could. */
  readonly mentionsState = this._mentionsState.asReadonly();
  readonly systemStatus = this._systemStatus.asReadonly();
  /** Mailings received and not processed yet; null when Dropscan is not available. */
  readonly scansNew = this._scansNew.asReadonly();
  /** Reminders that are due and not confirmed yet. */
  readonly reminders = this._reminders.asReadonly();

  /**
   * Unread messages in the inboxes. The folder cache of the e-mail module wins once loaded: it
   * already reflects what the user just read, the server's count follows with the next mail poll.
   */
  readonly mailUnread = computed(() => {
    const polled = this.polledInbox() ?? {};
    const folders = this.email.folders();
    return [...new Set([...Object.keys(polled), ...Object.keys(folders)])].reduce((sum, id) => {
      const cached = folders[id]?.find((f) => f.wellKnownName === 'inbox')?.unreadCount ?? -1;
      return sum + (cached >= 0 ? cached : polled[id] ?? 0);
    }, 0);
  });

  /** Unread messages in the beA inboxes; 0 until the user has opened a beA session. */
  readonly beaUnread = computed(() => Object.values(this.bea.folders()).flat()
    .filter((f) => f.type === 'INBOX')
    .reduce((sum, f) => sum + Math.max(0, f.unreadMessageCount), 0));

  /** Counters by module path, for the module bar and the mobile navigation. */
  readonly moduleCounts = computed<Record<string, number>>(() => ({
    communication: this.mailUnread(),
    bea: this.beaUnread(),
    scans: this._scansNew() ?? 0,
  }));

  private readonly username = computed(() => this.auth.user()?.username ?? null);

  constructor() {
    effect(() => {
      const user = this.username();
      untracked(() => {
        this.reset();
        if (user) { this.poll(); this.pollExternal(); }
      });
    });
    interval(POLL_MS).pipe(takeUntilDestroyed()).subscribe(() => this.poll());
    interval(EXTERNAL_POLL_MS).pipe(takeUntilDestroyed()).subscribe(() => this.pollExternal());
    // a reminder confirmed in another tab disappears here, too
    fromEvent<StorageEvent>(window, 'storage').pipe(takeUntilDestroyed()).subscribe((e) => {
      if (e.key === this.storageKey()) { this.dropDismissed(); }
    });
  }

  /** Re-reads mail counts, mentions and system status. */
  refresh(): void {
    const user = this.username();
    if (!user) { return; }
    this.http.get<NotificationsDto>(`${API_ROOT}/v8/notifications`).subscribe({
      next: (n) => {
        if (this.username() !== user) { return; }
        if (n.inboxUnread) { this.applyInboxUnread(n.inboxUnread); }
        // a mention completed while this request was under way must not come back
        if (n.openMentions) {
          this._mentions.set(n.openMentions.filter((m) => !this._completed().has(m.id)));
          this._mentionsState.set('ready');
        } else {
          this.mentionsFailed();
        }
        if (n.systemStatus) { this._systemStatus.set(n.systemStatus); }
      },
      error: () => { if (this.username() === user) { this.mentionsFailed(); } /* keep the values shown so far */ },
    });
  }

  private mentionsFailed(): void {
    if (this._mentionsState() !== 'ready') { this._mentionsState.set('error'); }
  }

  /** Marks a mention as done and removes it from the list. */
  markMentionDone(mentionId: string): Observable<unknown> {
    return this.http.put(`${API_ROOT}/v7/messages/mentions/${encodeURIComponent(mentionId)}/done`, {}).pipe(
      tap(() => {
        this._completed.update((ids) => new Set(ids).add(mentionId));
        this._mentions.update((list) => list.filter((m) => m.id !== mentionId));
      }),
    );
  }

  /** Confirms reminders: they are not shown again, also not after a reload or in other tabs. */
  dismiss(events: CalendarEvent[]): void {
    const now = Date.now();
    const dismissed = this.dismissed(now);
    for (const ev of events) { dismissed[reminderKey(ev)] = now; }
    const keys = new Set(events.map(reminderKey));
    this._reminders.update((list) => list.filter((r) => !keys.has(reminderKey(r))));
    this.sessionDismissed = dismissed;
    try {
      localStorage.setItem(this.storageKey(), JSON.stringify(dismissed));
    } catch { /* storage not available — confirmed for this page only */ }
  }

  private poll(): void {
    this.refresh();
    this.checkReminders();
  }

  private pollExternal(): void {
    const user = this.username();
    if (!user) { return; }
    // never logs in to beA on its own (desktop: BeaAccess.hasInstance())
    if (this.bea.sessionState() === 'ok') {
      for (const pb of this.bea.postboxes()) { this.bea.refreshFolders(pb.safeId); }
    }
    if (this.scansAvailable) {
      this.dropscan.listMailings(undefined, 'received').subscribe({
        next: (rows) => { if (this.username() === user) { this._scansNew.set((rows ?? []).length); } },
        error: () => { if (this._scansNew() === null) { this.scansAvailable = false; } },
      });
    }
  }

  private checkReminders(): void {
    const user = this.username();
    if (!user || !this.auth.hasRole('readArchiveFileRole')) { return; }
    const today = new Date();
    // one day back covers an appointment at midnight, one day ahead the longest lead time
    this.calendar.openAppointments(addDays(today, -1), addDays(today, 1)).subscribe({
      next: (events) => {
        if (this.username() !== user) { return; }
        const now = Date.now();
        const known = new Set([...Object.keys(this.dismissed(now)), ...this._reminders().map(reminderKey)]);
        const due = events.filter((ev) => isReminderDue(ev, user, now) && !known.has(reminderKey(ev)));
        if (due.length) { this._reminders.update((list) => [...list, ...due]); }
      },
      error: () => { /* next poll */ },
    });
  }

  /** Takes over new server counts; only changed ones, so a stale count does not undo a local read. */
  private applyInboxUnread(counts: Record<string, number>): void {
    const before = this.polledInbox();
    for (const [mailboxId, unread] of Object.entries(counts)) {
      if (before && before[mailboxId] !== unread) { this.email.setInboxUnread(mailboxId, unread); }
    }
    this.polledInbox.set(counts);
  }

  private reset(): void {
    this.polledInbox.set(null);
    this._mentions.set([]);
    this._mentionsState.set('loading');
    this._completed.set(new Set());
    this._systemStatus.set('normal');
    this._scansNew.set(null);
    this._reminders.set([]);
    this.scansAvailable = true;
    this.sessionDismissed = {};
  }

  private sessionDismissed: Record<string, number> = {};

  private storageKey(): string { return DISMISSED_PREFIX + (this.username() ?? ''); }

  private dismissed(now: number): Record<string, number> {
    let raw: string | null = null;
    try { raw = localStorage.getItem(this.storageKey()); } catch { /* storage not available */ }
    return { ...this.sessionDismissed, ...parseDismissed(raw, now) };
  }

  private dropDismissed(): void {
    const dismissed = this.dismissed(Date.now());
    this._reminders.update((list) => list.filter((r) => !(reminderKey(r) in dismissed)));
  }
}
