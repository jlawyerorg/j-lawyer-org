import { ChangeDetectionStrategy, Component, ElementRef, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { NotificationService } from './notification.service';
import { badgeText } from './reminder.util';

/** Header bell: number of open mentions of the user; opens the list to read and complete them. */
@Component({
  selector: 'jl-mentions-menu',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, TranslocoModule, IconComponent],
  host: { '(document:click)': 'closeOutside($event)', '(keydown.escape)': 'open.set(false)' },
  template: `
    <button type="button" class="bell" [title]="'header.mentions' | transloco: { n: notifications.mentions().length }"
            [attr.aria-label]="'header.mentions' | transloco: { n: notifications.mentions().length }"
            [attr.aria-expanded]="open()" (click)="toggle()">
      <jl-icon name="bell" />
      @if (badge(notifications.mentions().length); as b) { <span class="badge">{{ b }}</span> }
    </button>
    @if (open()) {
      <section class="menu" [attr.aria-label]="'desktop.messages.title' | transloco">
        <h2>{{ 'desktop.messages.title' | transloco }}</h2>
        @if (failed()) { <p class="err" role="alert">{{ 'header.mentionError' | transloco }}</p> }
        <ul>
          @for (m of notifications.mentions(); track m.id) {
            <li>
              <div class="info">
                <span><b>{{ m.sender }}</b> {{ m.sent | date: 'dd.MM.yyyy HH:mm' }}</span>
                <span class="text">{{ m.content }}</span>
                @if (m.caseId) { <a [routerLink]="['/cases', m.caseId]" (click)="open.set(false)">{{ m.caseFileNumber }} {{ m.caseName }}</a> }
              </div>
              <button type="button" class="done" [title]="'desktop.messages.done' | transloco"
                      [attr.aria-label]="'desktop.messages.done' | transloco" (click)="done(m.id)"><jl-icon name="check" [size]="15" /></button>
            </li>
          } @empty { <li class="none">{{ 'desktop.messages.empty' | transloco }}</li> }
        </ul>
      </section>
    }
  `,
  styles: [`
    :host { position: relative; display: block; }
    .bell {
      position: relative; width: 34px; height: 34px; display: grid; place-items: center; border-radius: 8px;
      background: transparent; border: 1px solid transparent; color: #b9c9d6; cursor: pointer;
    }
    .bell:hover { background: #ffffff14; color: #fff; }
    .badge {
      position: absolute; top: 1px; right: 1px; min-width: 15px; height: 15px; padding: 0 3px;
      background: var(--jl-red); color: #fff; font-size: .62rem; font-weight: 700;
      border-radius: 8px; display: grid; place-items: center; border: 2px solid var(--jl-navy);
    }
    .menu {
      position: absolute; top: 42px; right: 0; z-index: 50; width: 360px; max-height: 70vh;
      display: flex; flex-direction: column; background: var(--jl-surface); color: var(--jl-ink);
      border: 1px solid var(--jl-line-strong); border-radius: 12px; box-shadow: 0 12px 40px rgba(0,0,0,.3);
    }
    h2 { margin: 0; padding: 12px 14px 8px; font-size: .95rem; font-weight: 700; }
    .err { margin: 0; padding: 0 14px 8px; font-size: .82rem; color: var(--jl-red); }
    ul { list-style: none; margin: 0; padding: 0; overflow-y: auto; }
    li { display: flex; gap: 8px; padding: 9px 14px; border-top: 1px solid var(--jl-line); }
    .none { color: var(--jl-ink-soft); font-size: .86rem; }
    .info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; font-size: .8rem; color: var(--jl-ink-soft); overflow-wrap: anywhere; }
    .info b { color: var(--jl-ink); }
    .info a { color: var(--jl-blue); }
    .text { font-size: .86rem; color: var(--jl-ink); white-space: pre-line; }
    .done {
      align-self: start; width: 28px; height: 28px; display: grid; place-items: center; border-radius: 6px;
      border: 1px solid var(--jl-line-strong); background: transparent; color: var(--jl-ink-soft); cursor: pointer;
    }
    .done:hover { background: var(--jl-surface-alt); color: var(--jl-ink); }
    @media (max-width: 680px) { .menu { position: fixed; top: 54px; left: 8px; right: 8px; width: auto; } }
  `],
})
export class MentionsMenuComponent {
  protected readonly notifications = inject(NotificationService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly badge = badgeText;
  protected readonly open = signal(false);
  protected readonly failed = signal(false);

  protected toggle(): void {
    this.open.update((o) => !o);
    this.failed.set(false);
    if (this.open()) { this.notifications.refresh(); }
  }

  protected done(mentionId: string): void {
    this.failed.set(false);
    this.notifications.markMentionDone(mentionId).subscribe({ error: () => this.failed.set(true) });
  }

  /** composedPath, because a completed entry is already removed from the DOM at this point. */
  protected closeOutside(event: Event): void {
    if (this.open() && !event.composedPath().includes(this.host.nativeElement)) { this.open.set(false); }
  }
}
