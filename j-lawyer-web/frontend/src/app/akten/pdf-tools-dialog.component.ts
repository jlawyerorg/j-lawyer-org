import { HttpErrorResponse } from '@angular/common/http';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, OnInit, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { catchError, concatMap, EMPTY, expand, from, map, Observable, of, tap } from 'rxjs';
import { base64ToBytes } from '../shared/document-preview.models';
import { IconComponent } from '../shared/icon.component';
import { trustBlobResourceUrl } from '../shared/safe-url.util';
import { CaseDocument, Party } from './case.models';
import { CasesService } from './cases.service';
import { isConvertible, isPdf, PdfTool } from './document-actions.util';
import { PdfPreview, PdfRedaction, PdfStamp, PdfToolsService } from './pdf-tools.service';
import { uniqueFileName } from './send-filing.util';

const PAGE_BATCH = 20;
const PASSWORD_CHARS = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';

/** A preview on screen. `key` are the settings it was made with, `info` the note above it. */
interface Shown {
  key: string; url: SafeResourceUrl; content: string; info: string;
  params: Record<string, unknown>; skipped?: Record<string, string>;
}

/**
 * The PDF tools of the desktop client: merge, split, reorder pages, stamp, redact, shrink and
 * encrypt. The server does the work and stores the result; an encrypted copy is only downloaded.
 */
@Component({
  selector: 'jl-pdf-tools-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="ed-backdrop" (click)="close()"></div>
    <div class="ed-dialog" [class.pt-wide]="tool() === 'reorder' || overview()" [class.pt-split]="!!preview() && !results().length && !redaction()" role="dialog" aria-modal="true" [attr.aria-label]="'akten.docs.pdf.title.' + tool() | transloco" (keydown.escape)="close()">
      <header class="ed-head"><h2>{{ 'akten.docs.pdf.title.' + tool() | transloco }}</h2></header>
      <div class="pt-main">
      <div class="ed-body">
        @if (results().length || redaction()) {
          @for (r of results(); track $index) { <p class="pt-result" role="status"><jl-icon name="check" [size]="16" /> {{ r }}</p> }
          @if (skipNote(skipped()); as note) { <p class="ed-error" role="alert">{{ note }}</p> }
          @if (redaction(); as r) {
            @if (!r.document) { <p class="ed-error" role="alert">{{ (r.hits ? 'akten.docs.pdf.redact.incomplete' : 'akten.docs.pdf.redact.noHits') | transloco: { terms: r.remaining.join(', ') } }}</p> }
            @if (r.pagesWithoutText.length) { <p class="ed-error" role="alert">{{ 'akten.docs.pdf.redact.scans' | transloco: { pages: r.pagesWithoutText.join(', ') } }}</p> }
            @if (r.hits && r.notFound.length) { <p class="ed-hint">{{ 'akten.docs.pdf.redact.notFound' | transloco: { terms: r.notFound.join(', ') } }}</p> }
            @if (r.document) { <p class="ed-hint">{{ 'akten.docs.pdf.redact.check' | transloco }}</p> }
          }
        } @else {
          @if (tool() !== 'merge') { <p class="pt-docs">{{ docNames() }}</p> }

          @switch (tool()) {
            @case ('merge') {
              <div class="pt-tools">
                <span>{{ 'akten.docs.pdf.merge.total' | transloco: { pages: totals().pages, size: totals().size } }}</span>
                <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="reverse()">{{ 'akten.docs.pdf.merge.reverse' | transloco }}</button>
                <button type="button" class="btn-ghost btn-sm" [attr.aria-pressed]="overview()" (click)="overview.set(!overview())">{{ (overview() ? 'akten.docs.pdf.merge.list' : 'akten.docs.pdf.merge.overview') | transloco }}</button>
              </div>
              @if (overview()) {
                <div class="pt-pages">
                  @for (d of order(); track d.id; let i = $index) {
                    <div class="pt-page" [class.pt-over]="dragOver() === i" draggable="true" [title]="d.name"
                         (dragstart)="drag($event, i)" (dragover)="$event.preventDefault(); dragOver.set(i)" (drop)="drop($event, i)" (dragend)="dragOver.set(null)">
                      @if (covers()[d.id]?.image; as img) { <img [src]="'data:image/jpeg;base64,' + img" alt="" draggable="false" /> } @else { <span class="pt-blank"></span> }
                      <span class="pt-cap">{{ i + 1 }}. {{ d.name }}</span>
                      <span class="pt-foot">
                        <button type="button" class="pt-ic" [disabled]="busy() || i === 0" (click)="moveDoc(i, -1)" [attr.aria-label]="('akten.docs.pdf.up' | transloco) + ': ' + d.name"><jl-icon name="chevron-left" [size]="15" /></button>
                        <span>{{ pagesOf(d.id) }}</span>
                        <button type="button" class="pt-ic" [disabled]="busy() || i === order().length - 1" (click)="moveDoc(i, 1)" [attr.aria-label]="('akten.docs.pdf.down' | transloco) + ': ' + d.name"><jl-icon name="chevron-right" [size]="15" /></button>
                      </span>
                    </div>
                  }
                </div>
              } @else {
              <ol class="pt-list">
                @for (d of order(); track d.id; let i = $index) {
                  <li [class.pt-over]="dragOver() === i" draggable="true" (dragstart)="drag($event, i)" (dragover)="$event.preventDefault(); dragOver.set(i)" (drop)="drop($event, i)" (dragend)="dragOver.set(null)">
                    <span class="pt-name" [title]="d.name">{{ i + 1 }}. {{ d.name }}</span>
                    <span class="pt-count">{{ pagesOf(d.id) }}</span>
                    <button type="button" class="pt-ic" [disabled]="busy() || i === 0" (click)="moveDoc(i, -1)" [attr.aria-label]="('akten.docs.pdf.up' | transloco) + ': ' + d.name"><jl-icon name="chevron-up" [size]="15" /></button>
                    <button type="button" class="pt-ic" [disabled]="busy() || i === order().length - 1" (click)="moveDoc(i, 1)" [attr.aria-label]="('akten.docs.pdf.down' | transloco) + ': ' + d.name"><jl-icon name="chevron-down" [size]="15" /></button>
                  </li>
                }
              </ol>
              }
              <p class="ed-hint">{{ 'akten.docs.pdf.merge.hint' | transloco }}</p>
              @if (unusable().length) { <p class="ed-hint">{{ 'akten.docs.pdf.merge.unusable' | transloco: { names: unusable().join(', ') } }}</p> }
              <label class="ed-check"><input #toc type="checkbox" [checked]="withToc()" [disabled]="busy()" (change)="withToc.set(toc.checked)" /> {{ 'akten.docs.pdf.merge.toc' | transloco }}</label>
              <label class="ed-check"><input #num type="checkbox" [checked]="withNumbers()" [disabled]="busy()" (change)="withNumbers.set(num.checked)" /> {{ 'akten.docs.pdf.merge.numbers' | transloco }}</label>
            }
            @case ('split') {
              <label class="ed-field">
                <span>{{ 'akten.docs.pdf.split.after' | transloco }}</span>
                <input #sp type="text" inputmode="numeric" autofocus placeholder="2, 5" [value]="splitText()" [disabled]="busy()" (input)="splitText.set(sp.value)" (keydown.enter)="submit()" />
              </label>
              <p class="ed-hint">{{ splitHint() }}</p>
            }
            @case ('reorder') {
              <div class="pt-pages">
                @for (p of pages(); track p; let i = $index) {
                  <div class="pt-page" [class.pt-over]="dragOver() === i" draggable="true" [attr.data-page]="p"
                       (dragstart)="drag($event, i)" (dragover)="$event.preventDefault(); dragOver.set(i)" (drop)="drop($event, i)" (dragend)="dragOver.set(null)">
                    @if (images()[p - 1]; as img) { <img [src]="'data:image/jpeg;base64,' + img" alt="" draggable="false" /> } @else { <span class="pt-blank"></span> }
                    <span class="pt-foot">
                      <button type="button" class="pt-ic" [disabled]="busy() || i === 0" (click)="movePage(i, i - 1)" [attr.aria-label]="'akten.docs.pdf.reorder.forward' | transloco: { page: p }"><jl-icon name="chevron-left" [size]="15" /></button>
                      <span>{{ 'akten.docs.pdf.reorder.page' | transloco: { page: p } }}</span>
                      <button type="button" class="pt-ic" [disabled]="busy() || i === pages().length - 1" (click)="movePage(i, i + 1)" [attr.aria-label]="'akten.docs.pdf.reorder.back' | transloco: { page: p }"><jl-icon name="chevron-right" [size]="15" /></button>
                    </span>
                  </div>
                }
              </div>
              <p class="ed-hint">{{ 'akten.docs.pdf.reorder.hint' | transloco }}</p>
            }
            @case ('stamp') {
              @if (stamps().length) {
                <label class="ed-field">
                  <span>{{ 'akten.docs.pdf.stamp.configured' | transloco }}</span>
                  <select #cs [disabled]="busy()" (change)="pickStamp(+cs.value)">
                    @for (s of stamps(); track $index) { <option [value]="$index">{{ s.text }}</option> }
                  </select>
                </label>
              }
              <label class="ed-field"><span>{{ 'akten.docs.pdf.stamp.text' | transloco }}</span>
                <input #st type="text" maxlength="180" [value]="stamp().text" [disabled]="busy()" (input)="setStamp({ text: st.value })" /></label>
              <div class="ed-grid">
                <label class="ed-field"><span>{{ 'akten.docs.pdf.stamp.position' | transloco }}</span>
                  <select #pos [disabled]="busy()" (change)="setStamp({ position: pos.value })">
                    @for (p of positions; track p) { <option [value]="p" [selected]="p === stamp().position">{{ 'akten.docs.pdf.stamp.pos.' + p | transloco }}</option> }
                  </select></label>
                <label class="ed-field"><span>{{ 'akten.docs.pdf.stamp.color' | transloco }}</span>
                  <input #col type="color" class="pt-color" [value]="stamp().color" [disabled]="busy()" (input)="setStamp({ color: col.value })" /></label>
                <label class="ed-field"><span>{{ 'akten.docs.pdf.stamp.size' | transloco }}</span>
                  <input #sz type="number" min="6" max="80" [value]="stamp().fontSize" [disabled]="busy()" (input)="setStamp({ fontSize: sz.valueAsNumber })" /></label>
                <label class="ed-field"><span>{{ 'akten.docs.pdf.stamp.rotation' | transloco }}</span>
                  <input #rot type="number" min="-90" max="90" [value]="stamp().rotation" [disabled]="busy()" (input)="setStamp({ rotation: rot.valueAsNumber })" /></label>
              </div>
            }
            @case ('redact') {
              <label class="ed-field"><span>{{ 'akten.docs.pdf.redact.terms' | transloco }}</span>
                <textarea #tm rows="10" [value]="terms()" [disabled]="busy()" (input)="terms.set(tm.value)"></textarea></label>
              <p class="ed-hint">{{ 'akten.docs.pdf.redact.hint' | transloco }}</p>
            }
            @case ('shrink') {
              <label class="ed-field"><span>{{ 'akten.docs.pdf.shrink.quality' | transloco }}</span>
                <select #ql [disabled]="busy()" (change)="quality.set(+ql.value)">
                  @for (q of qualities; track q) { <option [value]="q" [selected]="q === quality()">{{ 'akten.docs.pdf.shrink.q' + q * 100 | transloco }}</option> }
                </select></label>
              <div class="ed-grid">
                <label class="ed-field"><span>{{ 'akten.docs.pdf.shrink.scale' | transloco }}</span>
                  <select #sc [disabled]="busy()" (change)="scale.set(+sc.value)">
                    @for (s of scales; track s) { <option [value]="s / 100" [selected]="s / 100 === scale()">{{ s }} %</option> }
                  </select></label>
                <label class="ed-field"><span>{{ 'akten.docs.pdf.shrink.colors' | transloco }}</span>
                  <select #cm [disabled]="busy()" (change)="colorMode.set(cm.value)">
                    @for (c of colorModes; track c) { <option [value]="c" [selected]="c === colorMode()">{{ 'akten.docs.pdf.shrink.' + c | transloco }}</option> }
                  </select></label>
              </div>
              <p class="ed-hint">{{ 'akten.docs.pdf.shrink.hint' | transloco }}</p>
            }
            @case ('encrypt') {
              @if (recipients().length) {
                <label class="ed-field"><span>{{ 'akten.docs.pdf.encrypt.recipient' | transloco }}</span>
                  <select #rc [disabled]="busy()" (change)="pickRecipient(rc.value)">
                    <option value="">{{ 'akten.docs.pdf.encrypt.noRecipient' | transloco }}</option>
                    @for (r of recipients(); track r.addressId) { <option [value]="r.addressId">{{ r.contact }}</option> }
                  </select></label>
                @if (recipientHint()) { <p class="ed-hint" role="status">{{ recipientHint() | transloco }}</p> }
              }
              <label class="ed-field"><span>{{ 'akten.docs.pdf.encrypt.password' | transloco }}</span>
                <input #pw type="text" autocomplete="off" spellcheck="false" [value]="password()" [disabled]="busy()" (input)="password.set(pw.value)" (keydown.enter)="submit()" /></label>
              <button type="button" class="btn-ghost btn-sm pt-gen" [disabled]="busy()" (click)="generatePassword()">{{ 'akten.docs.pdf.encrypt.generate' | transloco }}</button>
              <p class="ed-hint">{{ 'akten.docs.pdf.encrypt.hint' | transloco }}</p>
            }
          }

          @if (canOverwrite()) {
            <label class="ed-check"><input type="radio" name="pt-target" [checked]="overwrite()" [disabled]="busy()" (change)="overwrite.set(true)" /> {{ 'akten.docs.pdf.overwrite' | transloco }}</label>
            @if (docs().length === 1) {
              <label class="ed-check"><input type="radio" name="pt-target" [checked]="!overwrite()" [disabled]="busy()" (change)="overwrite.set(false)" /> {{ 'akten.docs.pdf.asNew' | transloco }}</label>
            }
          }
          @if (needsName()) {
            <label class="ed-field"><span>{{ (tool() === 'split' ? 'akten.docs.pdf.split.base' : 'akten.docs.transfer.fileName') | transloco }}</span>
              <input #fn type="text" [value]="fileName()" [disabled]="busy()" (input)="fileName.set(fn.value); nameEdited = true" (keydown.enter)="submit()" /></label>
          }
          @if (busy()) { <p class="ed-hint" role="status">{{ 'akten.docs.pdf.busy' | transloco }}</p> }
        }
        @if (error()) { <p class="ed-error" role="alert">{{ error() }}</p> }
      </div>
      @if (preview(); as p) {
        @if (!results().length && !redaction()) {
          <div class="pt-preview">
            <p class="ed-hint" role="status">{{ (p.key === requestKey() ? p.info : 'akten.docs.pdf.preview.outdated') | transloco: p.params }}</p>
            @if (skipNote(p.skipped); as note) { <p class="ed-error" role="alert">{{ note }}</p> }
            <iframe [src]="p.url" [title]="'akten.docs.pdf.preview.title' | transloco"></iframe>
          </div>
        }
      }
      </div>
      <footer class="ed-foot">
        @if (results().length || redaction()) {
          @if (redaction() && !redaction()!.document) { <button type="button" class="btn-ghost" (click)="redaction.set(null)">{{ 'akten.docs.pdf.redact.again' | transloco }}</button> }
          <button type="button" class="btn-primary" autofocus (click)="close()">{{ 'akten.docs.close' | transloco }}</button>
        } @else {
          <button type="button" class="btn-ghost" [disabled]="busy()" (click)="close()">{{ 'akten.editor.cancel' | transloco }}</button>
          @if (tool() === 'merge') { <button type="button" class="btn-ghost" [disabled]="!canSubmit()" (click)="download()">{{ 'akten.docs.pdf.merge.download' | transloco }}</button> }
          @if (canPreview()) { <button type="button" class="btn-ghost" [disabled]="!canSubmit()" (click)="showPreview()">{{ 'akten.docs.pdf.preview.button' | transloco }}</button> }
          <button type="button" class="btn-primary" [disabled]="!canSubmit()" (click)="submit()">{{ 'akten.docs.pdf.submit.' + tool() | transloco }}</button>
        }
      </footer>
    </div>
  `,
  styleUrls: ['../settings/finance-editor.css'],
  styles: [`
    .pt-wide { width: min(900px, calc(100vw - 32px)); }
    .pt-split { width: min(1280px, calc(100vw - 32px)); height: calc(100vh - 48px); }
    .pt-main { flex: 1 1 auto; min-height: 0; display: flex; }
    .pt-main > .ed-body { min-width: 0; }
    .pt-split .pt-main > .ed-body { flex: 0 0 400px; }
    .pt-preview { flex: 1 1 auto; min-width: 0; display: flex; flex-direction: column; gap: 8px; padding: 16px 16px 16px 0; }
    .pt-preview iframe { flex: 1 1 auto; width: 100%; border: 1px solid var(--jl-line-strong); border-radius: 8px; background: var(--jl-surface-alt); }
    @media (max-width: 900px) {
      .pt-split .pt-main { flex-direction: column; overflow-y: auto; }
      .pt-split .pt-main > .ed-body { flex: none; overflow: visible; }
      .pt-preview { flex: none; height: 75vh; padding: 0 16px 16px; }
    }
    .pt-tools { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; font-size: .8rem; color: var(--jl-ink-soft); }
    .pt-tools span { flex: 1 1 auto; }
    .pt-cap { font-size: .76rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .pt-docs, .pt-result { margin: 0; font-size: .88rem; overflow-wrap: anywhere; }
    .pt-docs { font-weight: 600; }
    .pt-result { display: flex; align-items: center; gap: 8px; }
    .pt-result jl-icon { flex: none; }
    .pt-list { list-style: none; margin: 0; padding: 0; font-size: .88rem; }
    .pt-list li { display: flex; align-items: center; gap: 4px; padding: 2px 4px 2px 10px; margin-bottom: 4px; border: 1px solid var(--jl-line); border-radius: 8px; background: var(--jl-surface-alt); cursor: grab; }
    .pt-list li.pt-over { border-color: var(--jl-blue); }
    .pt-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .pt-count { font-size: .76rem; color: var(--jl-ink-soft); white-space: nowrap; }
    .pt-ic { display: inline-grid; place-items: center; width: 28px; height: 28px; border: 0; border-radius: 7px; background: transparent; color: var(--jl-ink-soft); cursor: pointer; }
    .pt-ic:hover:not(:disabled) { background: var(--jl-surface-alt); color: var(--jl-ink); }
    .pt-ic:disabled { opacity: .35; cursor: default; }
    .pt-pages { display: grid; grid-template-columns: repeat(auto-fill, minmax(130px, 1fr)); gap: 10px; }
    .pt-page { display: flex; flex-direction: column; justify-content: space-between; gap: 4px; padding: 6px; border: 1px solid var(--jl-line); border-radius: 8px; background: var(--jl-surface-alt); cursor: grab; }
    .pt-page.pt-over { border-color: var(--jl-blue); }
    .pt-page img, .pt-blank { display: block; max-width: 100%; margin: auto; background: #fff; border: 1px solid var(--jl-line); }
    .pt-blank { width: 100%; aspect-ratio: 210 / 297; opacity: .5; }
    .pt-foot { display: flex; align-items: center; justify-content: space-between; font-size: .76rem; color: var(--jl-ink-soft); }
    .ed-field input.pt-color { height: 38px; padding: 3px; }
    .pt-gen { align-self: flex-start; }
  `],
})
export class PdfToolsDialogComponent implements OnInit {
  readonly docs = input.required<CaseDocument[]>();
  readonly caseId = input.required<string>();
  readonly tool = input.required<PdfTool>();
  /** File number and name of the case, for the name of a merged document. */
  readonly caseTitle = input('');
  /** Possible recipients of encrypted documents. */
  readonly parties = input<Party[]>([]);

  /** Documents of the case were added or changed. */
  readonly changed = output<void>();
  readonly closed = output<void>();

  private readonly pdf = inject(PdfToolsService);
  private readonly cases = inject(CasesService);
  private readonly transloco = inject(TranslocoService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly sanitizer = inject(DomSanitizer);

  protected readonly positions = ['TOPLEFT', 'TOPCENTER', 'TOPRIGHT', 'MIDDLE', 'BOTTOMLEFT', 'BOTTOMCENTER', 'BOTTOMRIGHT'];
  protected readonly qualities = [0.05, 0.1, 0.3, 0.5, 0.8, 1];
  protected readonly scales = [100, 90, 80, 70, 60, 50, 40, 30];
  protected readonly colorModes = ['COLOR', 'GRAY', 'BLACKWHITE'];

  protected readonly order = signal<CaseDocument[]>([]);
  protected readonly unusable = signal<string[]>([]);
  protected readonly withToc = signal(true);
  protected readonly withNumbers = signal(true);
  protected readonly pageCount = signal(0);
  protected readonly splitText = signal('');
  /** Page numbers in their new order. */
  protected readonly pages = signal<number[]>([]);
  protected readonly images = signal<string[]>([]);
  protected readonly dragOver = signal<number | null>(null);
  protected readonly stamps = signal<PdfStamp[]>([]);
  protected readonly stamp = signal<PdfStamp>({ text: '', fontSize: 50, color: '#ff0000', position: 'TOPRIGHT', rotation: 0 });
  protected readonly terms = signal('');
  protected readonly quality = signal(0.5);
  protected readonly scale = signal(1);
  protected readonly colorMode = signal('COLOR');
  protected readonly password = signal('');
  protected readonly overwrite = signal(true);
  protected readonly fileName = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly results = signal<string[]>([]);
  protected readonly redaction = signal<PdfRedaction | null>(null);
  /** Unreadable documents left out of a stored or downloaded result. */
  protected readonly skipped = signal<Record<string, string> | undefined>(undefined);
  protected readonly preview = signal<Shown | null>(null);
  protected readonly overview = signal(false);
  /** First page and page count by document id, for merging; null if there is no PDF rendering. */
  protected readonly covers = signal<Record<string, { image: string; pages: number } | null>>({});
  protected readonly recipientHint = signal('');
  protected nameEdited = false;
  private previewUrl = '';
  private recipient = '';
  private dragFrom: number | null = null;
  private taken = new Set<string>();
  /** Documents that are finished, so that a retry after an error does not process them again. */
  private readonly finished = new Set<string>();
  private readonly messages: string[] = [];

  /** One entry per contact, although it can be involved several times. */
  protected readonly recipients = computed(() => this.parties().filter((p, i, all) => p.addressId && all.findIndex((o) => o.addressId === p.addressId) === i));
  protected readonly totals = computed(() => {
    const covers = this.order().map((d) => this.covers()[d.id]);
    const pages = covers.reduce((sum, c) => sum + (c?.pages ?? 0), 0);
    return { pages: covers.every(Boolean) ? `${pages}` : pages ? `≥ ${pages}` : '…', size: size(this.order().reduce((sum, d) => sum + d.sizeBytes, 0)) };
  });
  protected readonly canPreview = computed(() => this.tool() === 'merge' || (this.docs().length === 1 && ['stamp', 'redact', 'shrink'].includes(this.tool())));
  /** The settings without the file name, which makes no difference for a preview. */
  private readonly request = computed<object>(() => {
    switch (this.tool()) {
      case 'merge': return { documentIds: this.order().map((d) => d.id), tableOfContents: this.withToc(), pageNumbers: this.withNumbers() };
      case 'stamp': return this.stamp();
      case 'redact': return { terms: this.termList() };
      case 'shrink': return { quality: this.quality(), scale: this.scale(), colorMode: this.colorMode() };
      default: return {};
    }
  });
  protected readonly requestKey = computed(() => JSON.stringify(this.request()));
  protected readonly docNames = computed(() => this.docs().map((d) => d.name).join(', '));
  protected readonly canOverwrite = computed(() => this.tool() === 'reorder' || this.tool() === 'shrink');
  protected readonly needsName = computed(() => this.docs().length === 1 || this.tool() === 'merge'
    ? this.tool() !== 'encrypt' && !(this.canOverwrite() && this.overwrite()) : false);
  /** The page numbers after which to split; null if the input is invalid. */
  private readonly splitAfter = computed(() => {
    const parts = this.splitText().split(/[\s,;]+/).filter(Boolean);
    const numbers = [...new Set(parts.map(Number))].sort((a, b) => a - b);
    const max = this.pageCount() ? this.pageCount() - 1 : Infinity;
    return numbers.length && numbers.every((n) => Number.isInteger(n) && n >= 1 && n <= max) ? numbers : null;
  });
  protected readonly splitHint = computed(() => {
    const t = (key: string, params: object) => this.transloco.translate(`akten.docs.pdf.split.${key}`, params);
    const after = this.splitAfter();
    const count = this.pageCount();
    if (!after || !count) { return this.docs().length > 1 ? t('many', {}) : count ? t('count', { n: count }) : ''; }
    const starts = [1, ...after.map((n) => n + 1)];
    return t('parts', { parts: starts.map((s, i) => { const end = after[i] ?? count; return s === end ? `${s}` : `${s}–${end}`; }).join(', ') });
  });
  protected readonly canSubmit = computed(() => {
    if (this.busy() || (this.needsName() && !this.fileName().trim())) { return false; }
    const s = this.stamp();
    switch (this.tool()) {
      case 'merge': return this.order().length > 1;
      case 'split': return !!this.splitAfter();
      case 'reorder': return this.pages().some((p, i) => p !== i + 1);
      case 'stamp': return !!s.text.trim() && s.fontSize >= 6 && s.fontSize <= 80 && s.rotation >= -90 && s.rotation <= 90;
      case 'redact': return this.termList().length > 0;
      case 'encrypt': return this.password().trim().length >= 5;
      default: return true;
    }
  });

  ngOnInit(): void {
    const docs = this.docs();
    const usable = docs.filter((d) => isPdf(d.ext) || isConvertible(d.ext));
    this.order.set(usable);
    this.unusable.set(docs.filter((d) => !usable.includes(d)).map((d) => d.name));
    this.suggestName();
    this.cases.caseDocumentNames(this.caseId()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((names) => {
      this.taken = new Set(names.map((n) => n.toLowerCase()));
      this.suggestName();
    });
    this.destroyRef.onDestroy(() => this.clearPreview());
    const id = docs[0].id;
    switch (this.tool()) {
      case 'merge':
        // one after another; a document without rendering is no error here
        from(usable).pipe(
          concatMap((d) => this.pdf.pages(d.id, 0, 1).pipe(
            map((r) => ({ image: r.images[0] ?? '', pages: r.pageCount })),
            catchError(() => of(null)),
            tap((cover) => this.covers.update((all) => ({ ...all, [d.id]: cover }))),
          )),
          takeUntilDestroyed(this.destroyRef),
        ).subscribe();
        break;
      case 'split':
        if (docs.length === 1) { this.load(this.pdf.pages(id, 0, 0), (r) => this.pageCount.set(r.pageCount)); }
        break;
      case 'reorder':
        this.load(this.pdf.pages(id, 0, PAGE_BATCH).pipe(
          expand((r) => (r.images.length && this.images().length < r.pageCount ? this.pdf.pages(id, this.images().length, PAGE_BATCH) : EMPTY)),
        ), (r) => {
          if (!this.pages().length) { this.pages.set(Array.from({ length: r.pageCount }, (_, i) => i + 1)); }
          this.images.update((all) => [...all, ...r.images]);
        });
        break;
      case 'stamp':
        this.load(this.pdf.stamps(), (stamps) => { this.stamps.set(stamps); this.pickStamp(0); });
        break;
      case 'redact':
        this.load(this.pdf.redactionTerms(id), (terms) => { if (!this.terms()) { this.terms.set(terms.join('\n')); } });
        break;
      case 'encrypt':
        this.generatePassword();
        break;
    }
  }

  protected moveDoc(index: number, by: number): void {
    this.order.update((docs) => moved(docs, index, index + by));
  }

  protected reverse(): void {
    this.order.update((docs) => [...docs].reverse());
  }

  protected pagesOf(id: string): string {
    const cover = this.covers()[id];
    return cover === undefined ? '…' : this.transloco.translate(cover ? 'akten.docs.pdf.merge.pages' : 'akten.docs.pdf.merge.noPages', { n: cover?.pages });
  }

  protected skipNote(skipped: Record<string, string> | undefined): string {
    const names = Object.entries(skipped ?? {}).map(([name, reason]) => `${name} (${reason})`);
    return names.length ? this.transloco.translate('akten.docs.pdf.merge.skipped', { names: names.join(', ') }) : '';
  }

  /** Takes over the password agreed with a party. */
  protected pickRecipient(addressId: string): void {
    this.recipient = addressId;
    this.recipientHint.set('');
    if (!addressId) { return; }
    this.password.set('');
    this.load(this.pdf.contactPassword(addressId), (password) => {
      // the answer for a recipient that is not selected any more must not be used
      if (this.recipient !== addressId) { return; }
      this.password.set(password);
      this.recipientHint.set(`akten.docs.pdf.encrypt.${password ? 'known' : 'unknown'}`);
    });
  }

  protected showPreview(): void {
    this.fetchPreview((r, key) => {
      this.clearPreview();
      if (!r.base64content) { this.error.set(this.transloco.translate('akten.docs.pdf.preview.noHits')); return; }
      const url = URL.createObjectURL(new Blob([base64ToBytes(r.base64content)], { type: 'application/pdf' }));
      this.previewUrl = url;
      const info = r.remaining?.length ? 'incomplete' : r.hits !== undefined ? 'hits' : r.oldSize !== undefined ? (r.size! < r.oldSize ? 'smaller' : 'notSmaller') : 'note';
      this.preview.set({
        key, url: trustBlobResourceUrl(this.sanitizer, url), skipped: r.skipped, content: r.base64content, info: `akten.docs.pdf.preview.${info}`,
        params: { n: r.hits, terms: r.remaining?.join(', '), old: size(r.oldSize ?? 0), size: size(r.size ?? 0) },
      });
    });
  }

  /** Saves the merged document locally instead of in the case. */
  protected download(): void {
    const finish = (content: string, skipped?: Record<string, string>) => {
      const name = this.fileName().trim();
      save(name.toLowerCase().endsWith('.pdf') ? name : `${name}.pdf`, content);
      this.skipped.set(skipped);
      this.message('encrypt.done', { name });
      this.results.set([...this.messages]);
    };
    const shown = this.preview();
    if (shown?.key === this.requestKey()) { finish(shown.content, shown.skipped); return; }
    this.fetchPreview((r) => finish(r.base64content ?? '', r.skipped));
  }

  private fetchPreview(next: (result: PdfPreview, key: string) => void): void {
    if (!this.canSubmit()) { return; }
    const key = this.requestKey();
    this.busy.set(true);
    this.error.set('');
    this.load(this.pdf.preview(this.tool(), this.docs()[0].id, this.request()), (r) => { this.busy.set(false); next(r, key); });
  }

  private clearPreview(): void {
    if (this.previewUrl) { URL.revokeObjectURL(this.previewUrl); }
    this.previewUrl = '';
    this.preview.set(null);
  }

  protected movePage(from: number, to: number): void {
    this.pages.update((pages) => moved(pages, from, to));
  }

  protected drag(ev: DragEvent, index: number): void {
    this.dragFrom = index;
    // Firefox starts dragging only with data
    ev.dataTransfer?.setData('text/plain', String(index));
  }

  protected drop(ev: DragEvent, index: number): void {
    ev.preventDefault();
    this.dragOver.set(null);
    if (this.dragFrom !== null && !this.busy()) {
      if (this.tool() === 'merge') { this.order.update((docs) => moved(docs, this.dragFrom!, index)); } else { this.movePage(this.dragFrom, index); }
    }
    this.dragFrom = null;
  }

  protected pickStamp(index: number): void {
    const stamp = this.stamps()[index];
    // the color input needs lower case
    if (stamp) { this.setStamp({ ...stamp, color: stamp.color.toLowerCase() }); }
  }

  protected setStamp(change: Partial<PdfStamp>): void {
    this.stamp.update((s) => ({ ...s, ...change }));
    this.suggestName();
  }

  protected generatePassword(): void {
    // values that would favor the first characters are dropped
    const limit = 256 - (256 % PASSWORD_CHARS.length);
    let password = '';
    while (password.length < 12) {
      const value = crypto.getRandomValues(new Uint8Array(1))[0];
      if (value < limit) { password += PASSWORD_CHARS[value % PASSWORD_CHARS.length]; }
    }
    this.password.set(password);
  }

  protected submit(): void {
    if (!this.canSubmit()) { return; }
    const docs = this.docs();
    const id = docs[0].id;
    const name = this.needsName() ? this.fileName().trim() : '';
    switch (this.tool()) {
      case 'merge':
        return this.run(this.pdf.merge({ documentIds: this.order().map((d) => d.id), fileName: name, tableOfContents: this.withToc(), pageNumbers: this.withNumbers() })
          .pipe(tap((r) => { this.skipped.set(r.skipped); this.stored(r.name); })));
      case 'split':
        return this.run(this.each((d) => this.pdf.split(d.id, this.splitAfter()!, name).pipe(tap((parts) => this.stored(parts.map((p) => p.name).join(', '))))));
      case 'reorder':
        return this.run(this.pdf.reorder(id, this.pages(), name).pipe(tap((r) => this.stored(r.name))));
      case 'stamp':
        return this.run(this.pdf.stamp(id, this.stamp(), name).pipe(tap((r) => this.stored(r.name))));
      case 'redact':
        return this.run(this.pdf.redact(id, this.termList(), name).pipe(tap((r) => {
          this.redaction.set(r);
          if (r.document) { this.message('redact.done', { n: r.hits, name: r.document.name }); }
        })), () => !!this.redaction()?.document);
      case 'shrink':
        return this.run(this.each((d) => this.pdf.shrink(d.id, { quality: this.quality(), scale: this.scale(), colorMode: this.colorMode(), fileName: name })
          .pipe(tap((r) => this.message(r.id ? 'shrink.done' : 'shrink.unchanged', { name: r.name, old: size(r.oldSize ?? 0), size: size(r.size) })))));
      case 'encrypt':
        return this.run(this.each((d) => this.pdf.encrypt(d.id, this.password()).pipe(tap((r) => { save(r.fileName, r.base64content); this.message('encrypt.done', { name: r.fileName }); }))), () => false);
    }
  }

  protected close(): void {
    if (this.busy()) { return; }
    // some of several documents may be finished although a later one failed
    if (this.finished.size && !this.results().length && this.tool() !== 'encrypt') { this.changed.emit(); }
    this.closed.emit();
  }

  protected termList(): string[] {
    return [...new Set(this.terms().split('\n').map((t) => t.trim()).filter((t) => t.length > 1))];
  }

  /** Processes the documents one after another; the server holds each of them in memory. */
  private each(work: (d: CaseDocument) => Observable<unknown>): Observable<unknown> {
    return from(this.docs().filter((d) => !this.finished.has(d.id))).pipe(concatMap((d) => work(d).pipe(tap(() => this.finished.add(d.id)))));
  }

  private run(work: Observable<unknown>, changes: () => boolean = () => true): void {
    this.busy.set(true);
    this.error.set('');
    work.subscribe({
      complete: () => {
        this.busy.set(false);
        this.results.set([...this.messages]);
        if (changes()) { this.changed.emit(); }
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  private load<T>(work: Observable<T>, next: (value: T) => void): void {
    work.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next, error: (e: unknown) => this.fail(e) });
  }

  private stored(name: string): void {
    this.message('stored', { name });
  }

  private message(key: string, params: object): void {
    this.messages.push(this.transloco.translate(`akten.docs.pdf.${key}`, params));
  }

  private suggestName(): void {
    if (this.nameEdited) { return; }
    const doc = (this.tool() === 'merge' ? this.order()[0] : null) ?? this.docs()[0];
    const dot = doc.name.lastIndexOf('.');
    const stem = dot > 0 ? doc.name.slice(0, dot) : doc.name;
    if (this.tool() === 'split') { this.fileName.set(stem); return; }
    if (this.tool() === 'merge' && this.caseTitle()) {
      // sv: yyyy-MM-dd in local time
      this.fileName.set(uniqueFileName(`${new Date().toLocaleDateString('sv')}_${this.caseTitle().replace(/[\\/:*?"<>|]+/g, '-')}.pdf`, this.taken));
      return;
    }
    const t = (key: string) => this.transloco.translate(`akten.docs.pdf.suffix.${key}`);
    const prefix = this.stamp().text.trim().replace(/[\\/:*?"<>|]+/g, '_').slice(0, 60);
    this.fileName.set(uniqueFileName(this.tool() === 'stamp' ? `${prefix || t('stamp')}_${stem}.pdf` : `${stem}_${t(this.tool())}.pdf`, this.taken));
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    const response = e instanceof HttpErrorResponse ? e : null;
    const body = response?.error as { message?: string; names?: string[] } | null;
    const t = (key: string, params = {}) => this.transloco.translate(`akten.docs.pdf.error.${key}`, params);
    if (response?.status === 409) {
      this.error.set(body?.names?.length ? t('names', { names: body.names.join(', ') }) : t('locked'));
    } else if (response?.status === 400) {
      // written for the user by the server, e.g. "Das PDF ist mit einem Passwort geschützt"
      this.error.set(/InvalidRequestException: (.+?)(?: \| caused by |$)/.exec(body?.message ?? '')?.[1] ?? t('failed'));
    } else {
      this.error.set(t(response?.status === 403 ? 'forbidden' : response?.status === 404 ? 'missing' : 'failed'));
    }
  }
}

function moved<T>(items: T[], from: number, to: number): T[] {
  const result = [...items];
  result.splice(to, 0, ...result.splice(from, 1));
  return result;
}

function size(bytes: number): string {
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

function save(name: string, base64: string): void {
  const url = URL.createObjectURL(new Blob([base64ToBytes(base64)], { type: 'application/pdf' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
