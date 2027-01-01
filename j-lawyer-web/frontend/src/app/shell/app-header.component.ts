import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { ThemeService } from '../core/theme.service';
import { LanguageService } from '../core/language.service';
import { AuthService } from '../core/auth/auth.service';
import { TimesheetTrackingService } from '../akten/timesheet-tracking.service';
import { TimesheetLogComponent } from '../akten/timesheet-log.component';
import { UserProfileComponent } from '../settings/user-profile.component';
import { MentionsMenuComponent } from '../notifications/mentions-menu.component';
import { NotificationService } from '../notifications/notification.service';
import { badgeText } from '../notifications/reminder.util';

/**
 * Navy top bar: wordmark (logo colors), global search, notifications, language switcher,
 * theme toggle, user avatar. Chrome stays navy in both themes (design-mockup.html).
 * All user-facing strings are translated (Transloco); labels come from public/i18n.
 */
@Component({
  selector: 'jl-app-header',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, IconComponent, TranslocoModule, MentionsMenuComponent, TimesheetLogComponent, UserProfileComponent],
  template: `
    <span class="wordmark">
      <span class="dots" aria-hidden="true"></span><b>j-lawyer</b>
      <span class="sub">{{ 'header.firm' | transloco }}</span>
    </span>

    <label class="search">
      <jl-icon name="search" [size]="15" />
      <input type="search" [placeholder]="'header.search' | transloco" [attr.aria-label]="'header.search' | transloco"
             (keydown.enter)="search($any($event.target).value)" />
    </label>

    <span class="spacer"></span>

    <a class="icon-btn search-link" routerLink="/search" [title]="'search.title' | transloco" [attr.aria-label]="'search.title' | transloco">
      <jl-icon name="search" />
    </a>

    <select
      class="lang"
      #langSel
      [value]="lang.current()"
      (change)="lang.use(langSel.value)"
      [attr.aria-label]="'header.language' | transloco"
    >
      @for (l of lang.languages; track l.code) {
        <option [value]="l.code">{{ l.code.toUpperCase() }}</option>
      }
    </select>

    <button
      type="button"
      class="icon-btn stopwatch"
      [class.running]="tracking.runningCount() > 0"
      [attr.aria-label]="'timelog.title' | transloco"
      [title]="(tracking.runningCount() > 0 ? 'timelog.runningTitle' : 'timelog.title') | transloco: { n: tracking.runningCount() }"
      (click)="tracking.open()"
    >
      <jl-icon name="clock" />
      @if (tracking.runningCount() > 0) { <span class="badge live">{{ tracking.runningCount() }}</span> }
    </button>

    @if (notifications.systemStatus() !== 'normal') {
      @let statusText = ('header.system.' + notifications.systemStatus()) | transloco;
      @if (auth.hasRole('sysAdminRole')) {
        <a class="icon-btn system" [class.error]="notifications.systemStatus() === 'error'" routerLink="/settings/system"
           [title]="statusText" [attr.aria-label]="statusText"><jl-icon name="alert" /></a>
      } @else {
        <span class="icon-btn system" [class.error]="notifications.systemStatus() === 'error'" role="img"
              [title]="statusText" [attr.aria-label]="statusText"><jl-icon name="alert" /></span>
      }
    }

    <a class="icon-btn mail-link" routerLink="/communication" [title]="'header.mailUnread' | transloco: { n: notifications.mailUnread() }"
       [attr.aria-label]="'header.mailUnread' | transloco: { n: notifications.mailUnread() }">
      <jl-icon name="mail" />
      @if (badge(notifications.mailUnread()); as b) { <span class="badge">{{ b }}</span> }
    </a>
    <jl-mentions-menu />
    <button
      type="button"
      class="icon-btn"
      [attr.aria-label]="(theme.theme() === 'dark' ? 'header.toLight' : 'header.toDark') | transloco"
      (click)="theme.toggle()"
    >
      <jl-icon [name]="theme.theme() === 'dark' ? 'sun' : 'moon'" />
    </button>
    <button type="button" class="avatar" [title]="auth.user()?.displayName ?? ''"
            [attr.aria-label]="'profile.open' | transloco" (click)="profileOpen.set(true)">
      {{ auth.user()?.initials ?? '' }}
    </button>
    <button
      type="button"
      class="icon-btn"
      [attr.aria-label]="'auth.signOut' | transloco"
      [title]="'auth.signOut' | transloco"
      (click)="auth.logout()"
    >
      <jl-icon name="logout" />
    </button>

    @if (tracking.dialogOpen()) {
      <jl-timesheet-log (close)="tracking.close()" />
    }

    @if (profileOpen()) {
      <jl-user-profile (close)="profileOpen.set(false)" />
    }
  `,
  styles: [`
    :host {
      display: flex; align-items: center; gap: 14px; height: 100%; padding: 0 14px;
      background: var(--jl-navy); color: #eaf1f7; border-bottom: 1px solid var(--jl-navy-line);
    }
    .wordmark { display: flex; align-items: center; gap: 8px; font-weight: 800; letter-spacing: -.02em; }
    .wordmark .dots {
      width: 9px; height: 9px; border-radius: 50%; background: var(--jl-red);
      box-shadow: 14px 0 0 var(--jl-green), 28px 0 0 var(--jl-blue); margin-right: 30px;
    }
    .wordmark b { color: #fff; }
    .wordmark .sub { color: #7f97ab; font-weight: 600; font-size: .82rem; }
    .search {
      flex: 1; max-width: 440px; display: flex; align-items: center; gap: 8px;
      background: #ffffff14; border: 1px solid #ffffff1f; color: #cddae6;
      padding: 7px 12px; border-radius: 8px;
    }
    .search input { all: unset; flex: 1; color: #eaf1f7; min-width: 0; font: inherit; }
    .search input::placeholder { color: #8ba0b2; }
    .spacer { flex: 1; }
    .lang {
      background: #ffffff14; color: #eaf1f7; border: 1px solid #ffffff1f;
      border-radius: 8px; padding: 6px 8px; font: inherit; font-size: .82rem; cursor: pointer;
    }
    .lang option { color: #14222e; }
    .icon-btn {
      position: relative; width: 34px; height: 34px; display: grid; place-items: center;
      border-radius: 8px; background: transparent; border: 1px solid transparent;
      color: #b9c9d6; cursor: pointer; transition: background .13s ease, color .13s ease;
    }
    .icon-btn:hover { background: #ffffff14; color: #fff; }
    .icon-btn.system { color: #f5b942; }
    .icon-btn.system.error { color: #ff7b84; }
    span.icon-btn { cursor: default; }
    .badge {
      position: absolute; top: 1px; right: 1px; min-width: 15px; height: 15px; padding: 0 3px;
      background: var(--jl-red); color: #fff; font-size: .62rem; font-weight: 700;
      border-radius: 8px; display: grid; place-items: center; border: 2px solid var(--jl-navy);
    }
    .avatar {
      width: 30px; height: 30px; border-radius: 50%; display: grid; place-items: center;
      background: linear-gradient(135deg, var(--jl-blue), #0a5b90); color: #fff;
      font-size: .78rem; font-weight: 700; border: 0; padding: 0; cursor: pointer; font-family: inherit;
      transition: box-shadow .13s ease;
    }
    .avatar:hover { box-shadow: 0 0 0 2px #ffffff40; }
    /* Stopwatch: steady when idle; pulses green + shows a live count while a timer runs. */
    .stopwatch.running { color: #4ade80; background: #4ade8022; animation: jl-pulse 1.15s ease-in-out infinite; }
    .stopwatch.running:hover { color: #86efac; background: #4ade8033; }
    .badge.live { background: var(--jl-green, #22c55e); }
    @keyframes jl-pulse { 0%, 100% { opacity: 1; } 50% { opacity: .45; } }
    @media (prefers-reduced-motion: reduce) { .stopwatch.running { animation: none; } }
    /* Phones have no room for the field: an icon opens the search page instead. */
    .search-link { display: none; }
    @media (max-width: 680px) { .search { display: none; } .search-link { display: grid; } .wordmark .sub { display: none; } }
    /* Narrow phones: everything has to fit in 360px; unread mail is shown in the bottom bar as well. */
    @media (max-width: 560px) { :host { gap: 2px; padding: 0 8px; } .wordmark b, .mail-link { display: none; } }
  `],
})
export class AppHeaderComponent {
  protected readonly theme = inject(ThemeService);
  protected readonly lang = inject(LanguageService);
  protected readonly auth = inject(AuthService);
  protected readonly tracking = inject(TimesheetTrackingService);
  protected readonly notifications = inject(NotificationService);
  protected readonly badge = badgeText;
  private readonly router = inject(Router);

  /** Whether the self-service profile dialog (header avatar) is open. */
  protected readonly profileOpen = signal(false);

  /** Opens the global search page with the term (?q=). */
  protected search(term: string): void {
    const q = (term ?? '').trim();
    if (q) {
      this.router.navigate(['/search'], { queryParams: { q } });
    }
  }
}
