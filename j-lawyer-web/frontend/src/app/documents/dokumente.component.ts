import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DecimalPipe, PercentPipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { DocumentPreviewComponent } from '../shared/document-preview.component';
import { DocumentContentService } from '../shared/document-content.service';
import { PreviewDoc, previewKindOf } from '../shared/document-preview.models';
import { DocumentsService } from './documents.service';
import { SearchHit } from './search.models';
import { buildQuery, highlightSegments, SEARCH_FIELDS, SearchField, Segment } from './search-query.util';

/** Selectable result limits (desktop: cmbMaxDocs). */
const LIMITS = [50, 100, 500, 1000];

/**
 * Dokumente module — a global, Lucene-backed fulltext search across all case documents
 * (GET /v8/search/fulltext, ACL-restricted server-side). Hits can be previewed inline via
 * the shared {@link DocumentPreviewComponent}, downloaded, or opened in their case, where the
 * document is marked. Field, limit and query are mirrored to the URL (?q=, ?field=, ?max=) so
 * searches are shareable. OpenSpec change {@code add-web-client}.
 */
@Component({
  selector: 'jl-dokumente',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, RouterLink, DecimalPipe, PercentPipe, DocumentPreviewComponent],
  template: `
    <section class="docs">
      <header class="docs-head">
        <h1>{{ 'dokumente.title' | transloco }}</h1>
        @if (hits(); as h) {
          <span class="count">{{ 'dokumente.count' | transloco: { n: h.length, s: (seconds() | number: '1.2-2') } }}</span>
        }
      </header>

      <div class="search-row">
        <select class="sel" [attr.aria-label]="'dokumente.field.label' | transloco" [title]="'dokumente.field.label' | transloco" (change)="setField($any($event.target).value)">
          @for (f of fields; track f) { <option [value]="f" [selected]="f === field()">{{ 'dokumente.field.' + f | transloco }}</option> }
        </select>
        <label class="search">
          <jl-icon name="search" [size]="16" />
          <input type="search" [placeholder]="(field() === 'content' ? 'dokumente.searchPlaceholder' : 'dokumente.fieldPlaceholder') | transloco"
                 [value]="query()" (input)="onSearch($any($event.target).value)" autofocus />
        </label>
        <select class="sel" [attr.aria-label]="'dokumente.limit' | transloco" [title]="'dokumente.limit' | transloco" (change)="setLimit($any($event.target).value)">
          @for (l of limits; track l) { <option [value]="l" [selected]="l === maxDocs()">{{ l }}</option> }
        </select>
      </div>

      <details class="syntax">
        <summary>{{ 'dokumente.syntax.title' | transloco }}</summary>
        <p>{{ 'dokumente.syntax.content' | transloco }}</p>
        <p>{{ 'dokumente.syntax.field' | transloco }}</p>
        <dl>
          @for (f of fields; track f) { @if (prefixes[f]) { <dt><code>{{ prefixes[f] }}</code></dt><dd>{{ 'dokumente.field.' + f | transloco }}</dd> } }
          <dt><code>text:</code></dt><dd>{{ 'dokumente.syntax.text' | transloco }}</dd>
        </dl>
        <dl>
          <dt><code>dateiname:quittung</code></dt><dd>{{ 'dokumente.syntax.substring' | transloco }}</dd>
          <dt><code>dateiname:*26-08*</code></dt><dd>{{ 'dokumente.syntax.wildcard' | transloco }}</dd>
          <dt><code>dateiname:"quittung.pdf"</code></dt><dd>{{ 'dokumente.syntax.exact' | transloco }}</dd>
        </dl>
        <p>{{ 'dokumente.syntax.unsupported' | transloco }}</p>
      </details>

      <div class="results">
        @if (loading()) {
          <p class="muted pad">{{ 'dokumente.searching' | transloco }}</p>
        } @else if (error()) {
          <p class="pad">
            {{ 'dokumente.error' | transloco }}
            <button type="button" class="btn-retry" (click)="runSearch(query())">{{ 'dokumente.retry' | transloco }}</button>
          </p>
        } @else if (hits() === null) {
          <p class="muted pad hint">{{ 'dokumente.hint' | transloco }}</p>
        } @else if (hits()?.length === 0) {
          <p class="muted pad">{{ 'dokumente.empty' | transloco }}</p>
        } @else {
          @if ((hits()?.length ?? 0) >= maxDocs()) {
            <p class="cap">{{ 'dokumente.capped' | transloco: { max: maxDocs() } }}</p>
          }
          @for (h of hits(); track h.id) {
            <article class="hit" [class.previewable]="canPreview(h)"
                     (click)="canPreview(h) ? preview(h) : download(h)">
              <span class="ext">{{ h.ext || '—' }}</span>
              <div class="hit-body">
                <div class="hit-top">
                  <span class="hit-name">{{ h.fileName }}</span>
                  @if (h.relevance !== null) {
                    <span class="score" [class.good]="h.relevance >= 0.5" [class.mid]="h.relevance > 0.2 && h.relevance < 0.5" [class.low]="h.relevance <= 0.2"
                          [title]="'dokumente.score' | transloco">{{ h.relevance | percent: '1.0-0' }}</span>
                  }
                </div>
                @if (h.snippet) {
                  <p class="snippet">
                    @for (seg of highlight(h.snippet); track $index) {
                      @if (seg.mark) { <mark>{{ seg.text }}</mark> } @else { {{ seg.text }} }
                    }…
                  </p>
                }
                <div class="hit-foot" (click)="$event.stopPropagation()">
                  @if (h.archiveFileId) {
                    <a class="case-link" [routerLink]="['/cases', h.archiveFileId]" [queryParams]="{ mark: h.id }">
                      <jl-icon name="cases" [size]="13" />{{ h.archiveFileNumber }} · {{ h.archiveFileName }}
                    </a>
                  }
                  @if (canPreview(h)) {
                    <button type="button" class="hit-btn" (click)="preview(h)">
                      <jl-icon name="search" [size]="13" />{{ 'dokumente.preview' | transloco }}
                    </button>
                  }
                  <button type="button" class="hit-btn" (click)="download(h)">
                    <jl-icon name="download" [size]="13" />{{ 'dokumente.download' | transloco }}
                  </button>
                </div>
              </div>
            </article>
          }
        }
      </div>
    </section>

    <jl-document-preview [doc]="previewDoc()" (closed)="previewDoc.set(null)" />
  `,
  styleUrl: './dokumente.component.css',
})
export class DokumenteComponent {
  private readonly docs = inject(DocumentsService);
  private readonly documents = inject(DocumentContentService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly limits = LIMITS;
  protected readonly prefixes = SEARCH_FIELDS;
  protected readonly fields = Object.keys(SEARCH_FIELDS) as SearchField[];
  protected readonly maxDocs = signal(LIMITS[0]);
  protected readonly field = signal<SearchField>('content');
  protected readonly query = signal('');
  /** null = no search run yet; [] = ran with no hits. */
  protected readonly hits = signal<SearchHit[] | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal(false);
  /** Duration of the last search. */
  protected readonly seconds = signal(0);
  /** The document currently shown in the shared preview overlay. */
  protected readonly previewDoc = signal<PreviewDoc | null>(null);

  private searchDebounce: ReturnType<typeof setTimeout> | null = null;
  private reqSeq = 0;
  /** The search the current results belong to; guards against re-running the same search. */
  private lastSearched = '';

  constructor() {
    // The ?q= query param is the source of truth, so searches are shareable/bookmarkable
    // and browser back/forward replays them. The URL — not the input — drives the search.
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const q = (params.get('q') ?? '').trim();
      const field = params.get('field') as SearchField;
      // ?fn=1 is the former "file names only" switch, kept for saved links
      this.field.set(this.fields.includes(field) ? field : params.get('fn') === '1' ? 'filename' : 'content');
      const max = Number(params.get('max'));
      this.maxDocs.set(LIMITS.includes(max) ? max : LIMITS[0]);
      this.query.set(q); // keep the input in sync (e.g. on a deep-linked load)
      if (!q) {
        this.reqSeq++; // drops a search still under way
        this.lastSearched = '';
        this.loading.set(false);
        this.error.set(false);
        this.hits.set(null);
      } else if (this.searchKey(q) !== this.lastSearched) {
        this.runSearch(q);
      }
    });
  }

  /** Debounces keystrokes, then reflects the term into the URL (?q=), which triggers the search. */
  protected onSearch(value: string): void {
    this.query.set(value);
    this.cancelDebounce();
    this.searchDebounce = setTimeout(() => this.pushUrl(), 300);
  }

  protected setField(field: SearchField): void {
    this.field.set(field);
    this.pushUrl();
  }

  protected setLimit(value: string): void {
    this.maxDocs.set(Number(value));
    this.pushUrl();
  }

  private cancelDebounce(): void {
    if (this.searchDebounce) { clearTimeout(this.searchDebounce); }
    this.searchDebounce = null;
  }

  private pushUrl(): void {
    this.cancelDebounce();
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        q: this.query().trim() || null,
        field: this.field() === 'content' ? null : this.field(),
        max: this.maxDocs() === LIMITS[0] ? null : this.maxDocs(),
      },
      replaceUrl: true,
    });
  }

  private searchKey(q: string): string { return `${this.maxDocs()} ${buildQuery(this.field(), q)}`; }

  /** Runs the fulltext search for a term (also used for retry). */
  protected runSearch(term: string): void {
    const q = term.trim();
    if (!q) {
      this.hits.set(null);
      return;
    }
    const seq = ++this.reqSeq;
    const start = performance.now();
    this.lastSearched = this.searchKey(q);
    this.loading.set(true);
    this.error.set(false);
    this.docs.searchFulltext(buildQuery(this.field(), q), this.maxDocs()).subscribe({
      next: (rows) => {
        if (seq !== this.reqSeq) {
          return;
        }
        this.seconds.set((performance.now() - start) / 1000);
        this.hits.set(rows);
        this.loading.set(false);
      },
      error: () => {
        if (seq !== this.reqSeq) {
          return;
        }
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  protected highlight(snippet: string): Segment[] { return highlightSegments(snippet, this.query()); }

  /** True when the document can be previewed inline (vs. download-only). */
  protected canPreview(h: SearchHit): boolean {
    return previewKindOf(h.ext) !== 'none';
  }

  /** Opens the shared preview overlay for a hit (download-only kinds just download). */
  protected preview(h: SearchHit): void {
    if (previewKindOf(h.ext) === 'none') {
      this.download(h);
      return;
    }
    this.previewDoc.set({ id: h.id, name: h.fileName, ext: h.ext });
  }

  /** Fetches a document's bytes and triggers a browser download with its file name. */
  protected download(h: SearchHit): void {
    this.documents.download({ id: h.id, name: h.fileName, ext: h.ext });
  }
}
