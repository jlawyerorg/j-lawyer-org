/** The fields of a calendar entry the reminder check needs (subset of CalendarEvent). */
export interface ReminderCandidate {
  id: string;
  type: string;
  begin: Date;
  done: boolean;
  assignee: string;
  reminderMinutes: number;
}

/** Keeps a reminder due shortly past the start, so the poll interval can not skip it. */
const GRACE_MS = 2 * 60_000;
/** How long a confirmation is remembered; the longest lead time is one day. */
const DISMISSED_KEEP_MS = 2 * 86_400_000;

/**
 * Whether an entry's reminder is due now — same rules as the desktop ReminderNotificationTimerTask:
 * open appointments with a reminder, assigned to the user or to nobody, from the lead time until
 * shortly after the start.
 */
export function isReminderDue(ev: ReminderCandidate, username: string, now: number): boolean {
  if (ev.type !== 'event' || ev.done || ev.reminderMinutes < 0) { return false; }
  if (ev.assignee && ev.assignee.toLowerCase() !== username.toLowerCase()) { return false; }
  const begin = ev.begin.getTime();
  return now >= begin - ev.reminderMinutes * 60_000 && now < begin + GRACE_MS;
}

/** Identifies a reminder; contains the start, so a rescheduled appointment reminds again. */
export function reminderKey(ev: Pick<ReminderCandidate, 'id' | 'begin'>): string {
  return `${ev.id}@${ev.begin.getTime()}`;
}

/** Reads the stored confirmations (reminder key → time of confirmation), dropping old ones. */
export function parseDismissed(raw: string | null, now: number): Record<string, number> {
  try {
    const all = JSON.parse(raw ?? '{}') as Record<string, unknown> | null;
    return Object.fromEntries(Object.entries(all ?? {})
      .filter((e): e is [string, number] => typeof e[1] === 'number' && now - e[1] < DISMISSED_KEEP_MS));
  } catch {
    return {};
  }
}

/** Badge text of a counter: '' when there is nothing to show, capped at 99+. */
export function badgeText(count: number | null | undefined): string {
  return !count || count < 0 ? '' : count > 99 ? '99+' : String(count);
}
