import { ChangeDetectionStrategy, Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { catchError, firstValueFrom, map, Observable, throwError } from 'rxjs';
import { IconComponent } from '../shared/icon.component';
import { DocumentNameTemplate, Party, PartyTypeOption } from './case.models';
import { CasesService } from './cases.service';
import { FolderOption } from './document-actions.component';
import { baseMeta } from './document-actions.util';
import { CreatedTemplateDocument, TemplatePlaceholderValue, TemplatesService } from './templates.service';

/** Result of a successful creation, handed to the case view. */
export interface DocumentFromTemplateResult {
  id: string;
  name: string;
  /** Whether the user asked to open the new document in the preview. */
  openPreview: boolean;
}

/** One placeholder row: the key, the value resolved from the case and the (possibly edited) value. */
interface PlaceholderRow {
  key: string;
  label: string;
  /** The value the server fills in when it is not overridden ('' when unknown). */
  resolved: string;
  value: string;
}

const LAST_FOLDER_KEY = 'jl.docFromTemplate.folder';
const EXT_RE = /\.(docx?|dotx?|odt|ott|rtf|xlsx?|ods|pptx?|odp|pdf|txt|html?|eml)$/i;

/**
 * "Dokument aus Vorlage erstellen" — web counterpart of the desktop AddDocumentFromTemplateDialog:
 * pick a template folder and a template, get a suggested file name (document name template /
 * "Benennungsschema" applied server-side), optionally override placeholder values, choose the
 * target folder within the case and create the document. Optionally converts the result to PDF.
 *
 * The placeholder values are prefilled with what the server resolves from the case
 * (GET /v8/templates/…/values); only values the user changed are sent as overrides. Against an
 * older server without that endpoint the dialog falls back to the keys only (empty = automatic).
 */
@Component({
  selector: 'jl-document-from-template',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, TranslocoModule, IconComponent],
  template: `
    <div class="dt-backdrop" (click)="tryClose()"></div>
    <div class="dt-dialog" role="dialog" aria-modal="true" [attr.aria-label]="'akten.fromTemplate.title' | transloco">
      <header class="dt-head">
        <h2>{{ 'akten.fromTemplate.title' | transloco }}</h2>
        <button type="button" class="icon-btn" (click)="tryClose()" [attr.aria-label]="'akten.fromTemplate.close' | transloco">
          <jl-icon name="close" [size]="18" />
        </button>
      </header>

      <div class="dt-body">
        <!-- Left: template folder + template selection -->
        <section class="dt-col dt-pick">
          <label class="dt-field">
            <span>{{ 'akten.fromTemplate.folder' | transloco }}</span>
            <select [ngModel]="folder()" (ngModelChange)="selectFolder($event)" [disabled]="foldersLoading()">
              @for (f of folderRows(); track f.path) {
                <option [value]="f.path">{{ f.label }}</option>
              }
            </select>
          </label>
          <div class="dt-search">
            <jl-icon name="search" [size]="14" />
            <input type="search" [ngModel]="filter()" (ngModelChange)="filter.set($event)"
                   [placeholder]="'akten.fromTemplate.filter' | transloco" />
          </div>
          <div class="dt-list" role="listbox">
            @if (templatesLoading()) {
              <p class="dt-muted">{{ 'akten.fromTemplate.loading' | transloco }}</p>
            } @else {
              @for (t of filteredTemplates(); track t) {
                <button type="button" class="dt-tpl" role="option" [class.sel]="template() === t" [attr.aria-selected]="template() === t"
                        (click)="selectTemplate(t)">
                  <jl-icon name="doc" [size]="14" />
                  <span>{{ t }}</span>
                </button>
              } @empty {
                <p class="dt-muted">{{ (filter() ? 'akten.fromTemplate.noMatch' : 'akten.fromTemplate.noTemplates') | transloco }}</p>
              }
            }
          </div>
        </section>

        <!-- Right: file name, target, options, placeholders -->
        <section class="dt-col dt-form">
          <label class="dt-field">
            <span>{{ 'akten.fromTemplate.nameTemplate' | transloco }}</span>
            <select [ngModel]="nameTemplateId()" (ngModelChange)="selectNameTemplate($event)">
              <option value="">{{ 'akten.fromTemplate.nameTemplateDefault' | transloco }}</option>
              @for (n of nameTemplates(); track n.id) { <option [value]="n.id">{{ n.displayName }}</option> }
            </select>
          </label>
          <label class="dt-field">
            <span>{{ 'akten.fromTemplate.fileName' | transloco }}</span>
            <div class="dt-name">
              <input type="text" [ngModel]="fileName()" (ngModelChange)="fileName.set($event)" (keydown.enter)="create()"
                     [disabled]="!template()" [placeholder]="nameLoading() ? ('akten.fromTemplate.nameLoading' | transloco) : ''" />
              @if (extension()) { <span class="dt-ext">.{{ extension() }}</span> }
            </div>
          </label>
          @if (nameProblem(); as p) { <p class="dt-warn">{{ p | transloco }}</p> }

          <label class="dt-field">
            <span>{{ 'akten.fromTemplate.target' | transloco }}</span>
            <select [ngModel]="targetFolder()" (ngModelChange)="targetFolder.set($event)">
              @for (f of folders(); track f.id) {
                <option [value]="f.isRoot ? '' : f.id">{{ indent(f.depth) }}{{ f.isRoot ? ('akten.docs.root' | transloco) : f.name }}</option>
              }
            </select>
          </label>

          <div class="dt-checks">
            <label class="dt-check">
              <input type="checkbox" [ngModel]="toPdf()" (ngModelChange)="toPdf.set($event)" />
              <span>{{ 'akten.fromTemplate.toPdf' | transloco }}</span>
            </label>
            <label class="dt-check">
              <input type="checkbox" [ngModel]="openAfter()" (ngModelChange)="openAfter.set($event)" />
              <span>{{ 'akten.fromTemplate.openAfter' | transloco }}</span>
            </label>
          </div>

          <div class="dt-ph">
            <div class="dt-ph-head">
              <h3>{{ 'akten.fromTemplate.placeholders' | transloco }}</h3>
              @if (placeholders().length) { <span class="dt-count">{{ placeholders().length }}</span> }
            </div>
            @if (!template()) {
              <p class="dt-muted">{{ 'akten.fromTemplate.pickTemplate' | transloco }}</p>
            } @else if (placeholdersLoading()) {
              <p class="dt-muted">{{ 'akten.fromTemplate.analyzing' | transloco }}</p>
            } @else if (!placeholders().length) {
              <p class="dt-muted">{{ 'akten.fromTemplate.noPlaceholders' | transloco }}</p>
            } @else {
              <p class="dt-hint">{{ 'akten.fromTemplate.placeholdersHint' | transloco }}</p>
              <div class="dt-ph-list">
                @for (p of placeholders(); track p.key; let i = $index) {
                  <label class="dt-ph-row">
                    <span class="dt-ph-key" [title]="p.key">{{ p.label }}</span>
                    <input type="text" [ngModel]="p.value" (ngModelChange)="setOverride(i, $event)"
                           [placeholder]="'akten.fromTemplate.auto' | transloco" />
                  </label>
                }
              </div>
            }
          </div>
        </section>
      </div>

      @if (error()) { <p class="dt-error">{{ error() }}</p> }

      <footer class="dt-foot">
        @if (done()) {
          <button type="button" class="btn-primary" (click)="tryClose()">{{ 'akten.fromTemplate.close' | transloco }}</button>
        } @else {
          <button type="button" class="btn-ghost" [disabled]="busy()" (click)="tryClose()">{{ 'akten.fromTemplate.cancel' | transloco }}</button>
          <button type="button" class="btn-primary" [disabled]="!canCreate()" (click)="create()">
            <jl-icon name="plus" [size]="15" />
            <span>{{ (busy() ? busyLabel() : 'akten.fromTemplate.create') | transloco }}</span>
          </button>
        }
      </footer>
    </div>
  `,
  styles: [`
    :host { display: contents; }
    .dt-backdrop { position: fixed; inset: 0; background: rgba(4, 12, 20, .45); z-index: 42; }
    .dt-dialog {
      position: fixed; z-index: 43; left: 50%; top: 50%; transform: translate(-50%, -50%);
      width: min(920px, calc(100vw - 32px)); height: min(640px, calc(100vh - 48px)); display: flex; flex-direction: column;
      background: var(--jl-surface); color: var(--jl-ink); border: 1px solid var(--jl-line-strong);
      border-radius: 14px; box-shadow: 0 24px 60px rgba(4, 12, 20, .4);
    }
    .dt-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 14px 16px; border-bottom: 1px solid var(--jl-line); }
    .dt-head h2 { margin: 0; font-size: 1rem; font-weight: 700; }
    .icon-btn { display: inline-grid; place-items: center; width: 32px; height: 32px; border: 0; border-radius: 8px; background: transparent; color: var(--jl-ink-soft); cursor: pointer; }
    .icon-btn:hover { background: var(--jl-surface-alt); }
    .dt-body { flex: 1 1 auto; min-height: 0; display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 6fr); }
    .dt-col { min-height: 0; display: flex; flex-direction: column; gap: 12px; padding: 14px 16px; }
    .dt-pick { border-right: 1px solid var(--jl-line); }
    .dt-form { overflow-y: auto; }
    .dt-field { display: flex; flex-direction: column; gap: 5px; font-size: .82rem; color: var(--jl-ink-faint); }
    .dt-field input, .dt-field select, .dt-ph-row input, .dt-search input {
      font: inherit; font-size: .88rem; color: var(--jl-ink); padding: 8px 10px; border: 1px solid var(--jl-line-strong);
      border-radius: 8px; background: var(--jl-surface); outline: none; min-width: 0;
    }
    .dt-field input:focus, .dt-field select:focus, .dt-ph-row input:focus, .dt-search input:focus { border-color: var(--jl-blue); }
    .dt-search { position: relative; display: flex; align-items: center; }
    .dt-search jl-icon { position: absolute; left: 10px; color: var(--jl-ink-faint); pointer-events: none; }
    .dt-search input { width: 100%; padding-left: 30px; }
    .dt-list { flex: 1 1 auto; min-height: 120px; overflow-y: auto; border: 1px solid var(--jl-line); border-radius: 10px; padding: 4px; }
    .dt-tpl {
      display: flex; align-items: center; gap: 8px; width: 100%; padding: 8px 10px; border: 0; border-radius: 7px;
      background: transparent; color: var(--jl-ink); font: inherit; font-size: .86rem; text-align: left; cursor: pointer;
    }
    .dt-tpl span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .dt-tpl:hover { background: var(--jl-surface-alt); }
    .dt-tpl.sel { background: color-mix(in srgb, var(--jl-blue) 14%, var(--jl-surface)); color: var(--jl-blue); font-weight: 600; }
    .dt-name { display: flex; align-items: center; gap: 6px; }
    .dt-name input { flex: 1 1 auto; }
    .dt-ext { font-size: .86rem; color: var(--jl-ink-soft); }
    .dt-checks { display: flex; flex-wrap: wrap; gap: 8px 18px; }
    .dt-check { display: inline-flex; align-items: center; gap: 7px; font-size: .85rem; color: var(--jl-ink); cursor: pointer; }
    .dt-ph { display: flex; flex-direction: column; gap: 8px; }
    .dt-ph-head { display: flex; align-items: center; gap: 8px; }
    .dt-ph-head h3 { margin: 0; font-size: .88rem; font-weight: 700; }
    .dt-count { font-size: .72rem; font-weight: 700; padding: 1px 7px; border-radius: 999px; background: var(--jl-surface-alt); color: var(--jl-ink-soft); }
    .dt-ph-list { display: flex; flex-direction: column; gap: 6px; }
    .dt-ph-row { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); align-items: center; gap: 8px; }
    .dt-ph-key { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: .76rem; color: var(--jl-ink-soft); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .dt-muted { margin: 6px 4px; font-size: .84rem; color: var(--jl-ink-faint); }
    .dt-hint { margin: 0; font-size: .78rem; color: var(--jl-ink-faint); }
    .dt-warn { margin: -6px 0 0; font-size: .78rem; color: #b26a00; }
    .dt-error { margin: 0; padding: 8px 16px; color: var(--jl-red); font-size: .84rem; border-top: 1px solid var(--jl-line); }
    .dt-foot { display: flex; justify-content: flex-end; gap: 8px; padding: 12px 16px; border-top: 1px solid var(--jl-line); }
    .btn-ghost { font: inherit; font-size: .86rem; padding: 8px 14px; border: 1px solid var(--jl-line-strong); border-radius: 8px; background: var(--jl-surface); color: var(--jl-ink); cursor: pointer; }
    .btn-ghost:hover:not(:disabled) { background: var(--jl-surface-alt); }
    .btn-primary { display: inline-flex; align-items: center; gap: 7px; font: inherit; font-size: .86rem; font-weight: 600; padding: 8px 16px; border: 0; border-radius: 8px; background: var(--jl-blue); color: #fff; cursor: pointer; }
    .btn-primary:hover:not(:disabled) { filter: brightness(1.06); }
    .btn-primary:disabled, .btn-ghost:disabled { opacity: .55; cursor: default; }

    @media (max-width: 760px) {
      .dt-dialog { left: 0; top: 0; transform: none; width: 100vw; height: 100dvh; max-height: none; border-radius: 0; border: 0; }
      .dt-body { display: block; overflow-y: auto; }
      .dt-pick { border-right: 0; border-bottom: 1px solid var(--jl-line); }
      .dt-list { max-height: 40vh; }
      .dt-form { overflow: visible; }
      .dt-ph-row { grid-template-columns: 1fr; gap: 3px; }
      .dt-foot .btn-ghost, .dt-foot .btn-primary { flex: 1 1 0; justify-content: center; }
    }
  `],
})
export class DocumentFromTemplateComponent implements OnInit {
  private readonly templatesApi = inject(TemplatesService);
  private readonly cases = inject(CasesService);
  private readonly transloco = inject(TranslocoService);
  private partyTypes: PartyTypeOption[] = [];

  readonly caseId = input.required<string>();
  /** The case's document folders (flattened tree) for the target-folder picker. */
  readonly folders = input<FolderOption[]>([]);
  /** Pre-selected target folder id ('' = case root). */
  readonly initialFolderId = input('');
  /** Names of the documents already in the case, to warn about duplicates before the server rejects them. */
  readonly existingNames = input<string[]>([]);
  /** The case's parties — their names replace the party-type codes (e.g. MANDANT) in the suggested file name. */
  readonly parties = input<Party[]>([]);

  readonly created = output<DocumentFromTemplateResult>();
  readonly closed = output<void>();

  protected readonly templateFolders = signal<string[]>([]);
  protected readonly foldersLoading = signal(true);
  protected readonly folder = signal('/');
  protected readonly templates = signal<string[]>([]);
  protected readonly templatesLoading = signal(false);
  protected readonly filter = signal('');
  protected readonly template = signal('');
  protected readonly nameTemplates = signal<DocumentNameTemplate[]>([]);
  protected readonly nameTemplateId = signal('');
  protected readonly fileName = signal('');
  protected readonly nameLoading = signal(false);
  protected readonly placeholders = signal<PlaceholderRow[]>([]);
  protected readonly placeholdersLoading = signal(false);
  protected readonly targetFolder = signal('');
  protected readonly toPdf = signal(false);
  protected readonly openAfter = signal(true);
  protected readonly busy = signal(false);
  protected readonly busyLabel = signal('akten.fromTemplate.creating');
  protected readonly error = signal<string | null>(null);
  /** Set when the document was created but a follow-up step (move / PDF) failed; the dialog then only offers "close". */
  protected readonly done = signal<DocumentFromTemplateResult | null>(null);

  /** Sequence number guarding against out-of-order responses when the template selection changes quickly. */
  private selectionSeq = 0;

  /** Folder paths with a readable, indented label ("/" → root). */
  protected readonly folderRows = computed(() => this.templateFolders().map((path) => {
    if (path === '/' || path === '') {
      return { path: '/', label: this.transloco.translate('akten.fromTemplate.rootFolder') };
    }
    const parts = path.split('/').filter(Boolean);
    return { path, label: `${'\u00a0\u00a0'.repeat(parts.length - 1)}${parts[parts.length - 1] ?? path}` };
  }));

  protected readonly filteredTemplates = computed(() => {
    const q = this.filter().trim().toLowerCase();
    return q ? this.templates().filter((t) => t.toLowerCase().includes(q)) : this.templates();
  });

  /** Upper/lower-case extension of the selected template (the server appends it to the file name). */
  protected readonly extension = computed(() => {
    const t = this.template();
    const dot = t.lastIndexOf('.');
    return dot > 0 ? t.substring(dot + 1) : '';
  });

  /** i18n key of a problem with the current file name, or null. */
  protected readonly nameProblem = computed<string | null>(() => {
    const name = this.fileName().trim();
    if (!this.template() || this.nameLoading()) { return null; }
    if (!name) { return 'akten.fromTemplate.nameRequired'; }
    if (EXT_RE.test(name)) { return 'akten.fromTemplate.nameNoExt'; }
    const full = `${sanitize(name)}.${this.extension()}`.toLowerCase();
    if (this.existingNames().some((n) => n.toLowerCase() === full)) { return 'akten.fromTemplate.nameExists'; }
    return null;
  });

  protected readonly canCreate = computed(() =>
    !this.busy() && !this.done() && !!this.template() && !this.nameLoading() && !this.placeholdersLoading() && this.nameProblem() === null);

  ngOnInit(): void {
    this.targetFolder.set(this.initialFolderId() ?? '');
    this.cases.partyTypes().subscribe((types) => {
      this.partyTypes = types;
      if (this.template()) { this.suggestName(this.selectionSeq); }
    });
    this.cases.documentNameTemplates().subscribe((rows) => {
      this.nameTemplates.set(rows);
      // "" (default option) means the server's default template; preselect it explicitly when known
      const def = rows.find((r) => r.defaultTemplate);
      if (def && !this.nameTemplateId()) { this.nameTemplateId.set(def.id); }
    });
    this.templatesApi.folders().subscribe({
      next: (paths) => {
        const list = paths.length ? paths : ['/'];
        this.templateFolders.set(list);
        this.foldersLoading.set(false);
        const last = readLastFolder();
        this.selectFolder(last && list.includes(last) ? last : list[0]);
      },
      error: (e: HttpErrorResponse) => {
        this.foldersLoading.set(false);
        this.error.set(this.msg('akten.fromTemplate.loadError', e));
      },
    });
  }

  protected indent(depth: number): string {
    return '\u00a0\u00a0'.repeat(Math.max(0, depth));
  }

  protected selectFolder(path: string): void {
    this.folder.set(path);
    writeLastFolder(path);
    this.template.set('');
    this.fileName.set('');
    this.placeholders.set([]);
    this.templates.set([]);
    this.templatesLoading.set(true);
    this.error.set(null);
    const seq = ++this.selectionSeq;
    this.templatesApi.templates(path).subscribe({
      next: (rows) => {
        if (seq !== this.selectionSeq) { return; }
        this.templates.set(rows);
        this.templatesLoading.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (seq !== this.selectionSeq) { return; }
        this.templatesLoading.set(false);
        this.error.set(this.msg('akten.fromTemplate.loadError', e));
      },
    });
  }

  protected selectTemplate(name: string): void {
    if (this.template() === name) { return; }
    this.template.set(name);
    this.error.set(null);
    const seq = ++this.selectionSeq;
    this.suggestName(seq);

    this.placeholders.set([]);
    this.placeholdersLoading.set(true);
    this.loadPlaceholders(this.folder(), name, this.caseId()).subscribe({
      next: (rows) => {
        if (seq !== this.selectionSeq) { return; }
        this.placeholders.set(rows.map(({ placeHolderKey: key, placeHolderValue: v }) =>
          ({ key, label: key.replace(/^\{\{|\}\}$/g, ''), resolved: v ?? '', value: v ?? '' })));
        this.placeholdersLoading.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (seq !== this.selectionSeq) { return; }
        this.placeholdersLoading.set(false);
        this.error.set(this.msg('akten.fromTemplate.analyzeError', e));
      },
    });
  }

  /** Placeholders with resolved values; falls back to the keys only when the v8 endpoint is missing (404/405). */
  private loadPlaceholders(folder: string, template: string, caseId: string): Observable<TemplatePlaceholderValue[]> {
    return this.templatesApi.placeholderValues(folder, template, caseId).pipe(
      catchError((e: HttpErrorResponse) => (e.status === 404 || e.status === 405)
        ? this.templatesApi.placeholders(folder, template, caseId).pipe(
          map((keys) => keys.map((placeHolderKey) => ({ placeHolderKey, placeHolderValue: '' }))))
        : throwError(() => e)),
    );
  }

  protected selectNameTemplate(id: string): void {
    this.nameTemplateId.set(id);
    if (this.template()) { this.suggestName(this.selectionSeq); }
  }

  /** Suggests the file name: the document name template applied server-side, extension stripped (like the desktop client). */
  private suggestName(seq: number): void {
    const tpl = this.template();
    const ext = this.extension();
    this.nameLoading.set(true);
    this.cases.computeDocumentName(this.caseId(), tpl, null, this.nameTemplateId()).subscribe((name) => {
      if (seq !== this.selectionSeq) { return; }
      let n = name || tpl;
      if (ext) { n = n.split(`.${ext}`).join(''); }
      n = this.replacePartyCodes(n);
      this.fileName.set(sanitize(n));
      this.nameLoading.set(false);
    });
  }

  /**
   * Replaces bare party-type codes (e.g. "MANDANT", "GEGNER") in a name with the name of the first
   * party of that type — as the desktop AddDocumentFromTemplateDialog does after applying the
   * naming scheme. Longest codes first so that "ANWALT2" is not hit by "ANWALT".
   */
  private replacePartyCodes(name: string): string {
    const parties = this.parties();
    const types = this.partyTypes
      .filter((t) => t.placeHolderKey)
      .sort((a, b) => b.placeHolderKey.length - a.placeHolderKey.length);
    let n = name;
    for (const t of types) {
      const party = parties.find((p) => p.involvementType === t.name && p.contact);
      if (party && n.includes(t.placeHolderKey)) {
        n = n.split(t.placeHolderKey).join(removeUmlauts(party.contact));
      }
    }
    return n;
  }

  protected setOverride(index: number, value: string): void {
    this.placeholders.update((rows) => rows.map((r, i) => (i === index ? { ...r, value } : r)));
  }

  protected tryClose(): void {
    if (this.busy()) { return; }
    const done = this.done();
    if (done) { this.created.emit(done); return; }
    this.closed.emit();
  }

  protected async create(): Promise<void> {
    if (!this.canCreate()) { return; }
    const caseId = this.caseId();
    const name = sanitize(this.fileName().trim());
    // only what the user changed; everything else the server resolves itself (as shown)
    const overrides: TemplatePlaceholderValue[] = this.placeholders()
      .filter((p) => p.value !== p.resolved && (p.resolved !== '' || p.value.trim() !== ''))
      .map((p) => ({ placeHolderKey: p.key, placeHolderValue: p.value }));

    this.error.set(null);
    this.busy.set(true);
    this.busyLabel.set('akten.fromTemplate.creating');
    let created: CreatedTemplateDocument;
    try {
      created = await firstValueFrom(this.templatesApi.create(this.folder(), this.template(), caseId, name, overrides));
    } catch (e) {
      this.busy.set(false);
      this.error.set(this.msg('akten.fromTemplate.createError', e as HttpErrorResponse));
      return;
    }

    // the endpoint always files into the case root — move into the chosen folder afterwards (as the desktop client does)
    const warnings: string[] = [];
    const target = this.targetFolder();
    if (target && target !== created.folderId) {
      this.busyLabel.set('akten.fromTemplate.moving');
      try {
        const docs = await firstValueFrom(this.cases.caseDocuments(caseId));
        const doc = docs.find((d) => d.id === created.id);
        if (!doc) { throw new Error('not found'); }
        await firstValueFrom(this.cases.updateDocumentMetadata({ ...baseMeta(doc, caseId), folderId: target }));
      } catch {
        warnings.push(this.transloco.translate('akten.fromTemplate.moveError'));
      }
    }

    if (this.toPdf()) {
      this.busyLabel.set('akten.fromTemplate.converting');
      try {
        await firstValueFrom(this.cases.convertDocumentToPdf(created.id));
      } catch {
        warnings.push(this.transloco.translate('akten.fromTemplate.pdfError'));
      }
    }

    this.busy.set(false);
    const result: DocumentFromTemplateResult = { id: created.id, name: created.name || `${name}.${this.extension()}`, openPreview: this.openAfter() };
    if (warnings.length) {
      // the document exists — show what went wrong afterwards and hand it over when the user closes the dialog
      this.error.set(warnings.join(' '));
      this.done.set(result);
      return;
    }
    this.created.emit(result);
  }

  /** The generic error text, followed by the server's explanation (exception class prefixes stripped). */
  private msg(key: string, e: HttpErrorResponse | null | undefined): string {
    const generic = this.transloco.translate(key);
    const message = e?.error?.message;
    if (typeof message !== 'string') { return generic; }
    const detail = message.split(' | caused by ')[0].replace(/^[\w.$]+:\s*/, '').trim();
    return detail ? `${generic} ${detail}` : generic;
  }
}

// ---------- module-scope helpers ----------

/** Characters that cannot be part of a file name (and would break the URL path segment). */
function sanitize(name: string): string {
  return name.replace(/[\\/:*?"<>|]/g, '_');
}

/** German umlauts and ß spelled out, as the desktop's StringUtils.removeSonderzeichen does for file names. */
function removeUmlauts(s: string): string {
  return s.replace(/ä/g, 'ae').replace(/ö/g, 'oe').replace(/ü/g, 'ue')
    .replace(/Ä/g, 'Ae').replace(/Ö/g, 'Oe').replace(/Ü/g, 'Ue').replace(/ß/g, 'ss');
}

function readLastFolder(): string | null {
  try { return localStorage.getItem(LAST_FOLDER_KEY); } catch { return null; }
}

function writeLastFolder(path: string): void {
  try { localStorage.setItem(LAST_FOLDER_KEY, path); } catch { /* storage unavailable */ }
}
