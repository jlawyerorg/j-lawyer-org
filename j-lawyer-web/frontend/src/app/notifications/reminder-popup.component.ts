import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { CalendarEvent } from '../calendar/calendar.models';
import { LINKED_DOCS_TOOLTIP_MAX, linkedDocsTooltip } from '../calendar/linked-documents.util';
import { IconComponent } from '../shared/icon.component';
import { NotificationService } from './notification.service';

/**
 * Appointment reminders, non-modal at the bottom right (desktop: ReminderNotificationDialog). Each
 * entry stays until it is confirmed or its case is opened.
 */
@Component({
  selector: 'jl-reminder-popup',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, TranslocoModule, IconComponent],
  template: `
    <div aria-live="polite">
      @if (notifications.reminders().length) {
        <section class="popup" [attr.aria-label]="'reminders.title' | transloco">
          <header>
            <jl-icon name="bell" [size]="16" />
            <h2>{{ 'reminders.title' | transloco }} ({{ notifications.reminders().length }})</h2>
          </header>
          <ul>
            @for (r of notifications.reminders(); track r.id + r.begin.getTime()) {
              <li [style.border-left-color]="r.color || null" [title]="r.description">
                <div class="info">
                  <b>{{ r.summary }}</b>
                  <span>{{ r.begin | date: 'dd.MM.yyyy HH:mm' }}</span>
                  @if (r.location) { <span>{{ 'reminders.location' | transloco }}: {{ r.location }}</span> }
                  @if (r.caseId) {
                    <a [routerLink]="['/cases', r.caseId]" (click)="notifications.dismiss([r])">{{ r.caseFileNumber }} {{ r.caseName }}</a>
                  }
                  @if (r.documents.length) {
                    <span class="docs" [title]="docsTooltip(r, 'reminders.moreDocuments' | transloco: { n: r.documents.length - maxDocs })">
                      <jl-icon name="paperclip" [size]="13" />
                      {{ (r.documents.length === 1 ? 'reminders.document' : 'reminders.documents') | transloco: { n: r.documents.length } }}
                    </span>
                  }
                </div>
                <div class="actions">
                  <button type="button" [title]="'reminders.confirm' | transloco" [attr.aria-label]="'reminders.confirm' | transloco"
                          (click)="notifications.dismiss([r])"><jl-icon name="check" [size]="16" /></button>
                  @if (r.location && canCopy) {
                    <button type="button" [title]="'reminders.copyLocation' | transloco" [attr.aria-label]="'reminders.copyLocation' | transloco"
                            (click)="copy(r.location)"><jl-icon name="pin" [size]="15" /></button>
                  }
                </div>
              </li>
            }
          </ul>
          <footer>
            <button type="button" class="all" (click)="notifications.dismiss(notifications.reminders())">{{ 'reminders.confirmAll' | transloco }}</button>
          </footer>
        </section>
      }
    </div>
  `,
  styles: [`
    /* above the modules' dialogs, like the desktop's always-on-top window */
    .popup {
      position: fixed; right: 16px; bottom: 16px; z-index: 90; width: min(400px, calc(100vw - 32px));
      max-height: min(420px, 70vh); display: flex; flex-direction: column;
      background: var(--jl-surface); color: var(--jl-ink); border: 1px solid var(--jl-line-strong);
      border-radius: 12px; box-shadow: 0 12px 40px rgba(0,0,0,.3);
    }
    header { display: flex; align-items: center; gap: 8px; padding: 12px 14px 8px; }
    h2 { margin: 0; font-size: .95rem; font-weight: 700; }
    ul { list-style: none; margin: 0; padding: 0 12px; overflow-y: auto; display: flex; flex-direction: column; gap: 6px; }
    li {
      display: flex; gap: 8px; padding: 8px 6px 8px 10px; border: 1px solid var(--jl-line);
      border-left: 5px solid var(--jl-green); border-radius: 8px;
    }
    .info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; font-size: .82rem; color: var(--jl-ink-soft); overflow-wrap: anywhere; }
    .info b { font-size: .92rem; color: var(--jl-ink); }
    .info a { color: var(--jl-blue); }
    .docs { display: inline-flex; align-items: center; gap: 4px; }
    .actions { display: flex; flex-direction: column; gap: 4px; }
    .actions button {
      width: 28px; height: 28px; display: grid; place-items: center; border: 0; border-radius: 6px;
      background: transparent; color: var(--jl-ink-soft); cursor: pointer;
    }
    .actions button:hover { background: var(--jl-surface-alt); color: var(--jl-ink); }
    footer { display: flex; justify-content: flex-end; padding: 8px 12px 12px; }
    .all {
      font: inherit; font-size: .84rem; font-weight: 600; padding: 7px 14px; border: 0; border-radius: 8px;
      background: var(--jl-blue); color: #fff; cursor: pointer;
    }
    /* phone: clear of the bottom navigation */
    @media (max-width: 680px) { .popup { bottom: 72px; } }
  `],
})
export class ReminderPopupComponent {
  protected readonly notifications = inject(NotificationService);
  protected readonly maxDocs = LINKED_DOCS_TOOLTIP_MAX;
  /** The clipboard is only available on https and localhost. */
  protected readonly canCopy = !!navigator.clipboard;

  protected docsTooltip(r: CalendarEvent, moreLabel: string): string {
    return linkedDocsTooltip(r.documents, moreLabel);
  }

  protected copy(text: string): void {
    navigator.clipboard.writeText(text).catch(() => undefined);
  }
}
