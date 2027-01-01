import { ChangeDetectionStrategy, Component, computed, DestroyRef, ElementRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { Subscription } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { IconComponent } from '../shared/icon.component';
import { GlobalSearchService, MAX_RESULTS, SEARCH_GROUPS, SearchGroup, SearchResult } from './global-search.service';

interface GroupState {
  loading: boolean;
  failed: boolean;
  rows: SearchResult[];
}

const ICONS: Record<SearchGroup, string> = {
  cases: 'cases', archived: 'cases', invoices: 'euro', events: 'calendar', contacts: 'contacts', documents: 'doc',
};
/** Rows per group before "show all". */
const PREVIEW_ROWS = 8;
const FILTER_KEY = 'jl.globalSearch.hidden';

/**
 * Global search over cases, invoices, calendar entries, contacts and documents (/search?q=),
 * mirroring the desktop client's GlobalSearchDialog: filter chips whose state is kept, results
 * per group, arrow keys to move through them. Runs on Enter, not while typing.
 */
@Component({
  selector: 'jl-global-search',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, DecimalPipe, RouterLink, TranslocoModule, IconComponent],
  host: { '(keydown.arrowdown)': 'move($event, 1)', '(keydown.arrowup)': 'move($event, -1)' },
  template: `
    <h1>{{ 'search.title' | transloco }}</h1>
    <label class="box">
      <jl-icon name="search" [size]="16" />
      <input #box class="nav" type="search" autofocus [value]="query()" [placeholder]="'header.search' | transloco"
             [attr.aria-label]="'header.search' | transloco" (keydown.enter)="submit(box.value)" />
    </label>
    <div class="chips" role="group" [attr.aria-label]="'search.filter' | transloco">
      @for (g of groups; track g) {
        <button type="button" class="chip" [class.on]="!hidden().includes(g)" [attr.aria-pressed]="!hidden().includes(g)"
                (click)="toggle(g)">{{ 'search.group.' + g | transloco }}</button>
      }
    </div>

    @if (!query()) {
      <p class="note">{{ 'search.hint' | transloco }}</p>
    } @else if (nothingFound()) {
      <p class="note" role="status">{{ 'search.empty' | transloco: { q: query() } }}</p>
    }
    @for (g of visible(); track g) {
      @if (states()[g]; as s) {
        @if (s.loading || s.failed || s.rows.length) {
          <section>
            <h2>
              <jl-icon [name]="icons[g]" [size]="16" />{{ 'search.group.' + g | transloco }}
              @if (s.rows.length) { <span class="count">{{ s.rows.length }}{{ s.rows.length >= max[g] ? '+' : '' }}</span> }
              @if (g === 'documents' && s.rows.length) {
                <a class="all" routerLink="/documents" [queryParams]="{ q: query() }">{{ 'search.openDocuments' | transloco }} ›</a>
              }
            </h2>
            @if (s.loading) {
              <p class="note">{{ 'search.loading' | transloco }}</p>
            } @else if (s.failed) {
              <p class="note" role="alert">{{ 'search.error' | transloco }}
                <button type="button" class="link" (click)="load(g)">{{ 'search.retry' | transloco }}</button></p>
            }
            @for (r of expanded().includes(g) ? s.rows : s.rows.slice(0, previewRows); track r.id) {
              <a class="row nav" [class.muted]="g === 'archived'" [routerLink]="r.link" [queryParams]="r.queryParams">
                <span class="title">{{ r.title }}</span>
                <span class="sub">
                  @if (r.typeKey) { <span>{{ r.typeKey | transloco }}</span> }
                  @if (r.date) { <span>{{ r.date | date: (r.timed ? 'dd.MM.yyyy HH:mm' : 'dd.MM.yyyy') }}</span> }
                  @for (d of r.details; track $index) { <span>{{ d }}</span> }
                  @if (r.amount !== undefined) { <span>{{ r.amount | number: '1.2-2' }} {{ r.currency }}</span> }
                </span>
              </a>
            }
            @if (s.rows.length > previewRows && !expanded().includes(g)) {
              <button type="button" class="link more" (click)="expand(g)">{{ 'search.showAll' | transloco: { n: s.rows.length } }}</button>
            }
            @if (s.rows.length >= max[g] && expanded().includes(g)) {
              <p class="note">{{ 'search.capped' | transloco: { n: max[g] } }}</p>
            }
          </section>
        }
      }
    }
  `,
  styles: [`
    :host { display: block; max-width: 900px; }
    h1 { margin: 0 0 14px; font-size: 1.5rem; font-weight: 800; letter-spacing: -.01em; }
    .box {
      display: flex; align-items: center; gap: 9px; padding: 10px 13px; color: var(--jl-ink-soft);
      background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 10px;
    }
    .box:focus-within { border-color: var(--jl-blue); }
    .box input { flex: 1; min-width: 0; font: inherit; border: 0; outline: 0; background: transparent; color: var(--jl-ink); }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; margin: 12px 0 16px; }
    .chip {
      font: inherit; font-size: .84rem; font-weight: 600; padding: 5px 13px; border-radius: 20px; cursor: pointer;
      background: var(--jl-surface); color: var(--jl-ink-soft); border: 1px solid var(--jl-line-strong);
    }
    .chip.on { color: var(--jl-blue); border-color: var(--jl-blue); background: color-mix(in srgb, var(--jl-blue) 10%, var(--jl-surface)); }
    section { margin-bottom: 14px; background: var(--jl-surface); border: 1px solid var(--jl-line); border-radius: 12px; overflow: hidden; }
    h2 { display: flex; align-items: center; gap: 8px; margin: 0; padding: 11px 16px; font-size: .95rem; font-weight: 700; }
    h2 jl-icon { color: var(--jl-blue); }
    .count { color: var(--jl-ink-soft); font-size: .8rem; font-weight: 600; }
    .all { margin-left: auto; font-size: .82rem; font-weight: 600; color: var(--jl-blue); text-decoration: none; }
    .row { display: block; padding: 9px 16px; border-top: 1px solid var(--jl-line); color: var(--jl-ink); text-decoration: none; overflow-wrap: anywhere; }
    .row:hover, .row:focus-visible { background: var(--jl-surface-alt); }
    .row:focus-visible { outline: 2px solid var(--jl-blue); outline-offset: -2px; }
    .title { display: block; font-weight: 600; font-size: .92rem; }
    .muted .title { color: var(--jl-ink-soft); }
    .sub { font-size: .82rem; color: var(--jl-ink-soft); }
    .sub span + span::before { content: ' · '; }
    .note { margin: 0; padding: 10px 16px; font-size: .88rem; color: var(--jl-ink-soft); }
    .link { font: inherit; font-size: .84rem; font-weight: 600; color: var(--jl-blue); background: none; border: 0; padding: 0; cursor: pointer; }
    .more { display: block; width: 100%; padding: 10px 16px; text-align: left; border-top: 1px solid var(--jl-line); }
  `],
})
export class GlobalSearchComponent {
  private readonly api = inject(GlobalSearchService);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly running = new Map<SearchGroup, Subscription>();

  protected readonly icons = ICONS;
  protected readonly max = MAX_RESULTS;
  protected readonly previewRows = PREVIEW_ROWS;
  /** The groups the user may search at all. */
  protected readonly groups = SEARCH_GROUPS.filter((g) =>
    this.auth.hasRole(g === 'contacts' ? 'readAddressRole' : 'readArchiveFileRole'));
  protected readonly query = signal('');
  protected readonly hidden = signal<string[]>(readHidden());
  protected readonly expanded = signal<SearchGroup[]>([]);
  protected readonly states = signal<Partial<Record<SearchGroup, GroupState>>>({});
  protected readonly visible = computed(() => this.groups.filter((g) => !this.hidden().includes(g)));
  protected readonly nothingFound = computed(() => this.visible().every((g) => {
    const s = this.states()[g];
    return !!s && !s.loading && !s.failed && s.rows.length === 0;
  }));

  constructor() {
    inject(ActivatedRoute).queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      this.run((params.get('q') ?? '').trim());
    });
    inject(DestroyRef).onDestroy(() => this.cancel());
  }

  /** The term lives in the URL, so results survive "back" and can be linked. */
  protected submit(term: string): void {
    const q = term.trim();
    if (q === this.query()) {
      this.run(q); // same URL: the router would not navigate
    } else {
      this.router.navigate(['/search'], { queryParams: { q: q || null } });
    }
  }

  protected toggle(group: SearchGroup): void {
    this.hidden.update((h) => h.includes(group) ? h.filter((g) => g !== group) : [...h, group]);
    try { localStorage.setItem(FILTER_KEY, JSON.stringify(this.hidden())); } catch { /* storage not available */ }
    if (this.query() && !this.hidden().includes(group) && !this.states()[group]) {
      this.load(group);
    }
  }

  protected expand(group: SearchGroup): void {
    this.expanded.update((e) => [...e, group]);
  }

  protected load(group: SearchGroup): void {
    this.running.get(group)?.unsubscribe();
    this.setState(group, { loading: true, failed: false, rows: [] });
    this.running.set(group, this.api.search(group, this.query()).subscribe({
      next: (rows) => this.setState(group, { loading: false, failed: false, rows }),
      error: () => this.setState(group, { loading: false, failed: true, rows: [] }),
    }));
  }

  /** Arrow keys move the focus between the search box and the results. */
  protected move(event: Event, step: number): void {
    const stops = Array.from(this.host.nativeElement.querySelectorAll<HTMLElement>('.nav'));
    const index = stops.indexOf(event.target as HTMLElement);
    const next = index < 0 ? undefined : stops[index + step];
    if (next) {
      event.preventDefault();
      next.focus();
    }
  }

  private run(q: string): void {
    this.cancel();
    this.query.set(q);
    this.expanded.set([]);
    this.states.set({});
    if (q) { this.visible().forEach((g) => this.load(g)); }
  }

  private cancel(): void {
    this.running.forEach((s) => s.unsubscribe());
    this.running.clear();
  }

  private setState(group: SearchGroup, state: GroupState): void {
    this.states.update((all) => ({ ...all, [group]: state }));
  }
}

function readHidden(): string[] {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(FILTER_KEY) ?? '[]');
    return Array.isArray(value) ? value.filter((v): v is string => typeof v === 'string') : [];
  } catch {
    return [];
  }
}
