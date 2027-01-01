import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { concatMap, debounceTime, forkJoin, from, map, Observable, of, Subject, Subscription, switchMap, tap } from 'rxjs';
import { TemplateFilesService } from '../settings/template-files.service';
import { DocumentContentService } from '../shared/document-content.service';
import { IconComponent } from '../shared/icon.component';
import { CaseDocument, CaseOverview } from './case.models';
import { CasesService } from './cases.service';
import { TransferMode } from './document-actions.util';
import { flattenCaseFolders, uniqueFileName } from './send-filing.util';

interface Row { doc: CaseDocument; name: string; }
interface Target { id: string; fileNumber: string; name: string; archived: boolean; }
interface FolderChoice { id: string; label: string; }

/**
 * Duplicates documents, copies or moves them into another case (metadata, labels and attachment
 * relations are kept by the server) or saves them as document templates. File names are suggested
 * as in the desktop client: by the naming scheme when duplicating and moving, unchanged otherwise.
 */
@Component({
  selector: 'jl-document-transfer-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="ed-backdrop" (click)="close()"></div>
    <div class="ed-dialog" role="dialog" aria-modal="true" [attr.aria-label]="'akten.docs.transfer.title.' + mode() | transloco" (keydown.escape)="close()">
      <header class="ed-head"><h2>{{ 'akten.docs.transfer.title.' + mode() | transloco }}</h2></header>
      <div class="ed-body">
        @if (result(); as r) {
          <p class="dt-result" role="status"><jl-icon name="check" [size]="16" /> {{ r }}</p>
        } @else {
          @if (needsCase()) {
            @if (target(); as t) {
              <div class="dt-target">
                <jl-icon name="cases" [size]="15" /><strong>{{ t.fileNumber }}</strong><span class="dt-name">{{ t.name }}</span>
                <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="clearTarget()">{{ 'bulkSave.change' | transloco }}</button>
              </div>
              @if (t.archived) { <p class="ed-hint">{{ 'akten.docs.transfer.archived' | transloco }}</p> }
            } @else {
              <label class="ed-field">
                <span>{{ 'akten.docs.transfer.case' | transloco }}</span>
                <input #q type="search" autofocus autocomplete="off" [placeholder]="'bulkSave.searchPlaceholder' | transloco"
                       (input)="term.set(q.value); search$.next(q.value)" />
              </label>
              @for (c of hits(); track c.id) {
                <button type="button" class="dt-hit" (click)="pick(c)"><strong>{{ c.fileNumber }}</strong><span class="dt-name">{{ c.name }}</span></button>
              } @empty {
                @if (searched()) { <p class="ed-hint">{{ 'akten.docs.transfer.noCase' | transloco }}</p> }
              }
            }
          }
          @if (folders().length) {
            <label class="ed-field">
              <span>{{ 'akten.docs.targetFolder' | transloco }}</span>
              <select #folder [disabled]="busy()" (change)="selectFolder(folder.value)">
                @for (f of folders(); track f.id) { <option [value]="f.id" [selected]="f.id === folderId()">{{ f.label }}</option> }
              </select>
            </label>
          }
          @if (ready()) {
            @for (r of rows(); track r.doc.id; let i = $index) {
              <label class="ed-field">
                <span>{{ 'akten.docs.transfer.fileName' | transloco }}@if (rows().length > 1) { · {{ r.doc.name }} }</span>
                <input #n type="text" [value]="r.name" [disabled]="busy()" [class.dt-bad]="conflicts().has(i)" [attr.aria-invalid]="conflicts().has(i)"
                       (input)="rename(i, n.value)" (keydown.enter)="submit()" />
              </label>
            }
            @if (conflicts().size) { <p class="ed-error" role="alert">{{ 'akten.docs.transfer.conflict' | transloco }}</p> }
            @if (mode() === 'move') { <p class="ed-hint">{{ 'akten.docs.transfer.moveHint' | transloco }}</p> }
          }
          @if (error()) { <p class="ed-error" role="alert">{{ error() }}</p> }
        }
      </div>
      <footer class="ed-foot">
        @if (result()) {
          <button type="button" class="btn-primary" autofocus (click)="close()">{{ 'akten.docs.close' | transloco }}</button>
        } @else {
          <button type="button" class="btn-ghost" [disabled]="busy()" (click)="close()">{{ 'akten.editor.cancel' | transloco }}</button>
          <button type="button" class="btn-primary" [disabled]="!canSubmit()" (click)="submit()">{{ 'akten.docs.transfer.submit.' + mode() | transloco }}</button>
        }
      </footer>
    </div>
  `,
  styleUrls: ['../settings/finance-editor.css'],
  styles: [`
    .dt-target, .dt-hit { display: flex; align-items: center; gap: 8px; width: 100%; min-width: 0; font: inherit; font-size: .88rem; color: var(--jl-ink); }
    .dt-target { margin-bottom: 12px; }
    .dt-hit { padding: 8px 10px; border: 0; border-bottom: 1px solid var(--jl-line); background: transparent; text-align: left; cursor: pointer; }
    .dt-hit:hover, .dt-hit:focus-visible { background: var(--jl-surface-alt); }
    .dt-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .dt-result { display: flex; align-items: center; gap: 8px; margin: 0; }
    input.dt-bad { border-color: var(--jl-red, #d14343); }
  `],
})
export class DocumentTransferDialogComponent implements OnInit {
  readonly docs = input.required<CaseDocument[]>();
  readonly caseId = input.required<string>();
  readonly mode = input.required<TransferMode>();

  /** Documents of the current case were added or removed. */
  readonly changed = output<void>();
  readonly closed = output<void>();

  private readonly cases = inject(CasesService);
  private readonly contents = inject(DocumentContentService);
  private readonly templates = inject(TemplateFilesService);
  private readonly transloco = inject(TranslocoService);

  protected readonly needsCase = computed(() => this.mode() === 'copy' || this.mode() === 'move');
  protected readonly search$ = new Subject<string>();
  protected readonly term = signal('');
  protected readonly searched = signal(false);
  protected readonly hits = signal<CaseOverview[]>([]);
  protected readonly target = signal<Target | null>(null);
  protected readonly folders = signal<FolderChoice[]>([]);
  protected readonly folderId = signal('');
  protected readonly rows = signal<Row[]>([]);
  /** Lower-case names already in use at the target. */
  private readonly taken = signal(new Set<string>());
  protected readonly ready = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly result = signal('');
  private loading?: Subscription;
  private savedTemplates = 0;

  protected readonly conflicts = computed(() => {
    const names = this.rows().map((r) => finalName(r).toLowerCase());
    return new Set(names.flatMap((n, i) => (this.taken().has(n) || names.indexOf(n) !== i ? [i] : [])));
  });
  protected readonly canSubmit = computed(() => this.ready() && !this.busy() && !this.conflicts().size && this.rows().every((r) => r.name.trim()));

  constructor() {
    this.search$.pipe(
      tap(() => this.searched.set(false)),
      debounceTime(250),
      switchMap((q) => (q.trim().length < 2 ? of(null) : this.cases.searchCases(q.trim(), 15))),
      takeUntilDestroyed(),
    ).subscribe((found) => {
      // moving within a case is done with "In Ordner verschieben"
      this.hits.set((found ?? []).filter((c) => this.mode() !== 'move' || c.id !== this.caseId()));
      this.searched.set(found !== null);
    });
  }

  ngOnInit(): void {
    this.rows.set(this.docs().map((doc) => ({ doc, name: doc.name })));
    if (this.mode() === 'duplicate') {
      this.load(this.suggest(this.caseId(), true));
    } else if (this.mode() === 'template') {
      this.load(this.templates.folders('documents').pipe(
        tap((paths) => this.folders.set(paths.map((p) => ({ id: p, label: p === '/' ? this.transloco.translate('settings.templates.root') : p })))),
        tap(() => this.folderId.set('/')),
        switchMap(() => this.templateNames('/')),
      ));
    }
  }

  protected pick(c: CaseOverview): void {
    this.target.set({ id: c.id, fileNumber: c.fileNumber, name: c.name, archived: c.archived });
    this.hits.set([]);
    this.searched.set(false);
    this.folderId.set('');
    this.load(forkJoin([this.cases.caseFolders(c.id), this.suggest(c.id, this.mode() === 'move')]).pipe(
      tap(([root]) => this.folders.set(flattenCaseFolders(root, this.transloco.translate('akten.docs.rootFolder'))
        .map((f) => ({ id: f.id, label: '\u00a0\u00a0'.repeat(f.depth) + f.name })))),
    ));
  }

  protected clearTarget(): void {
    this.loading?.unsubscribe();
    this.target.set(null);
    this.folders.set([]);
    this.ready.set(false);
    this.error.set('');
  }

  protected selectFolder(id: string): void {
    this.folderId.set(id);
    if (this.mode() === 'template') { this.load(this.templateNames(id)); }
  }

  protected rename(index: number, name: string): void {
    this.rows.update((rows) => rows.map((r, i) => (i === index ? { ...r, name } : r)));
  }

  protected submit(): void {
    if (!this.canSubmit()) { return; }
    const rows = this.rows();
    const mode = this.mode();
    this.busy.set(true);
    this.error.set('');
    if (mode === 'duplicate') {
      this.cases.duplicateDocument(rows[0].doc.id, finalName(rows[0])).subscribe({
        next: () => { this.changed.emit(); this.closed.emit(); },
        error: (e: unknown) => this.fail(e),
      });
    } else if (mode === 'template') {
      const folder = this.folderId();
      from(rows).pipe(concatMap((row) => this.contents.content(row.doc.id).pipe(
        switchMap((dto) => this.templates.upload('documents', folder, finalName(row), (dto.base64content ?? '').replace(/\s/g, ''))),
        // a saved row must not be sent again if a later one fails
        tap(() => { this.savedTemplates++; this.rows.update((all) => all.filter((r) => r !== row)); }),
      ))).subscribe({
        complete: () => this.finish(this.savedTemplates, this.folders().find((f) => f.id === folder)?.label ?? folder),
        error: (e: unknown) => this.fail(e),
      });
    } else {
      const target = this.target()!;
      this.cases.transferDocuments({
        documentIds: rows.map((r) => r.doc.id), targetCaseId: target.id, targetFolderId: this.folderId(),
        newFileNames: Object.fromEntries(rows.map((r) => [r.doc.id, finalName(r)])), move: mode === 'move',
      }).subscribe({
        next: () => { this.finish(rows.length, target.fileNumber); this.changed.emit(); },
        error: (e: unknown) => this.fail(e),
      });
    }
  }

  protected close(): void {
    if (!this.busy()) { this.closed.emit(); }
  }

  private finish(n: number, target: string): void {
    this.busy.set(false);
    this.result.set(this.transloco.translate(`akten.docs.transfer.done.${this.mode()}`, { n, target }));
  }

  /** Prepares folders and names; submitting is possible once it is through. */
  private load(work: Observable<unknown>): void {
    this.loading?.unsubscribe();
    this.ready.set(false);
    this.error.set('');
    this.loading = work.subscribe({ next: () => this.ready.set(true), error: (e: unknown) => this.fail(e) });
  }

  /** Suggests free names in a case, optionally by the default naming scheme. */
  private suggest(caseId: string, scheme: boolean): Observable<unknown> {
    const now = new Date();
    return forkJoin({
      taken: this.cases.caseDocumentNames(caseId),
      names: forkJoin(this.docs().map((d) => (scheme ? this.cases.computeDocumentName(caseId, d.name, now, '') : of(d.name)))),
    }).pipe(map(({ taken, names }) => this.setNames(taken, this.docs(), names)));
  }

  private templateNames(folder: string): Observable<unknown> {
    const docs = this.rows().map((r) => r.doc);
    return this.templates.files('documents', folder).pipe(map((taken) => this.setNames(taken, docs, docs.map((d) => d.name))));
  }

  private setNames(takenNames: string[], docs: CaseDocument[], names: string[]): void {
    const taken = new Set(takenNames.map((n) => n.toLowerCase()));
    const used = new Set(taken);
    this.taken.set(taken);
    this.rows.set(docs.map((doc, i) => {
      const name = uniqueFileName(names[i], used);
      used.add(name.toLowerCase());
      return { doc, name };
    }));
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    const response = e instanceof HttpErrorResponse ? e : null;
    const names = (response?.error as { names?: string[] } | null)?.names ?? [];
    if (response?.status === 409 && (names.length || this.mode() === 'template')) {
      // also names of documents in the recycle bin, which the document list does not contain
      this.taken.update((t) => new Set([...t, ...names.map((n) => n.toLowerCase())]));
      if (!names.length) { this.error.set(this.transloco.translate('settings.templates.error.exists')); }
      return;
    }
    const key = response?.status === 409 ? 'locked' : response?.status === 403 ? 'forbidden' : response?.status === 404 ? 'missing' : 'failed';
    this.error.set(this.transloco.translate(`akten.docs.transfer.error.${key}`));
  }
}

/** The entered name; the document's extension is added again if it was removed. */
function finalName(row: Row): string {
  const name = row.name.trim();
  const dot = row.doc.name.lastIndexOf('.');
  const ext = dot > 0 ? row.doc.name.slice(dot) : '';
  return name.toLowerCase().endsWith(ext.toLowerCase()) ? name : name + ext;
}
