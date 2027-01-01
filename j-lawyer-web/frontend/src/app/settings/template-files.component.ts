import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { catchError, concatMap, from, map, Observable, of, Subscription, toArray } from 'rxjs';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { DocumentPreviewComponent } from '../shared/document-preview.component';
import { base64ToBytes, fileKindIcon, mimeOf, PreviewDoc, textToBase64 } from '../shared/document-preview.models';
import { TemplateFilesService, TemplateKind } from './template-files.service';

/** Name dialog for creating, renaming, copying and moving. */
interface NameDialog {
  titleKey: string;
  /** Extension that is kept and shown behind the name; '' for folders. */
  ext: string;
  /** Whether the target folder can be chosen as well. */
  withFolder: boolean;
  run: (name: string, folder: string) => Observable<unknown>;
  /** Folder to show afterwards; default: the current one. */
  after?: (name: string) => string;
}
interface DeleteDialog { message: string; run: () => Observable<unknown>; after?: string; }

/** What the server can fill with placeholders. */
const ACCEPT = '.odt,.ods,.docx';

/**
 * Administration of document templates (with folders) or letterheads (flat), mirroring the desktop
 * client's TemplatesTreePanel: create from the master template, upload, rename/move, copy, delete,
 * preview, download. Contents are edited outside the browser and uploaded again via "replace".
 */
@Component({
  selector: 'jl-template-files',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, DocumentPreviewComponent],
  template: `
    @if (errors().length) {
      <div class="tf-error" role="alert">@for (e of errors(); track $index) { <p>{{ e }}</p> }</div>
    }
    <div class="tf" [class.flat]="!hasFolders()">
      @if (hasFolders()) {
        <section class="tf-folders" [attr.aria-label]="'settings.templates.folders' | transloco">
          <div class="tf-bar">
            <button type="button" class="btn-ghost btn-sm" (click)="newFolder()">{{ 'settings.templates.newFolder' | transloco }}</button>
            <button type="button" class="icon-btn" [disabled]="folder() === '/'" (click)="renameFolder()"
                    [title]="'settings.templates.renameFolder' | transloco" [attr.aria-label]="'settings.templates.renameFolder' | transloco"><jl-icon name="edit" [size]="15" /></button>
            <button type="button" class="icon-btn danger" [disabled]="folder() === '/'" (click)="askDeleteFolder()"
                    [title]="'settings.templates.deleteFolder' | transloco" [attr.aria-label]="'settings.templates.deleteFolder' | transloco"><jl-icon name="trash" [size]="15" /></button>
          </div>
          @for (f of folders(); track f) {
            <button type="button" class="tf-folder" [class.sel]="f === folder()" [style.padding-left.px]="10 + depth(f) * 16"
                    [attr.aria-current]="f === folder() ? 'true' : null" (click)="open(f)">
              <jl-icon name="folder" [size]="15" />{{ f === '/' ? ('settings.templates.root' | transloco) : baseName(f) }}
            </button>
          }
        </section>
      }

      <section class="tf-files">
        <div class="tf-bar">
          <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="newFile('.odt')">{{ 'settings.templates.newText' | transloco }}</button>
          @if (hasFolders()) {
            <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="newFile('.ods')">{{ 'settings.templates.newSheet' | transloco }}</button>
          }
          <button type="button" class="btn-ghost btn-sm" [disabled]="busy()" (click)="picker.click()">{{ 'settings.templates.upload' | transloco }}</button>
          <input #picker type="file" hidden multiple [accept]="accept" (change)="upload(picker)" />
          <input #replacer type="file" hidden (change)="replace(replacer)" />
        </div>
        @if (loading()) {
          <p class="tf-muted">{{ 'settings.loading' | transloco }}</p>
        } @else if (loadError()) {
          <p class="tf-muted">{{ 'settings.loadError' | transloco }}
            <button type="button" class="btn-ghost btn-sm" (click)="reload()">{{ 'search.retry' | transloco }}</button></p>
        } @else {
          @for (n of files(); track n) {
            <div class="tf-file">
              <jl-icon [name]="icon(n)" [size]="16" />
              <button type="button" class="tf-name" [title]="'settings.templates.preview' | transloco" (click)="preview(n)">{{ n }}</button>
              <span class="tf-actions">
                <button type="button" class="icon-btn" (click)="download(n)" [title]="'settings.templates.download' | transloco" [attr.aria-label]="'settings.templates.download' | transloco"><jl-icon name="download" [size]="15" /></button>
                <button type="button" class="icon-btn" [disabled]="busy()" (click)="pickReplacement(n, replacer)" [title]="'settings.templates.replace' | transloco" [attr.aria-label]="'settings.templates.replace' | transloco"><jl-icon name="refresh" [size]="15" /></button>
                <button type="button" class="icon-btn" (click)="rename(n)" [title]="renameKey() | transloco" [attr.aria-label]="renameKey() | transloco"><jl-icon name="edit" [size]="15" /></button>
                <button type="button" class="icon-btn" (click)="copy(n)" [title]="'settings.templates.copy' | transloco" [attr.aria-label]="'settings.templates.copy' | transloco"><jl-icon name="doc" [size]="15" /></button>
                <button type="button" class="icon-btn danger" (click)="askDelete(n)" [title]="'settings.delete' | transloco" [attr.aria-label]="'settings.delete' | transloco"><jl-icon name="trash" [size]="15" /></button>
              </span>
            </div>
          } @empty {
            <p class="tf-muted">{{ 'settings.templates.empty' | transloco }}</p>
          }
        }
        <p class="ed-hint">{{ 'settings.templates.editHint' | transloco }}</p>
      </section>
    </div>

    @if (nameDialog(); as d) {
      <div class="ed-backdrop" (click)="closeDialogs()"></div>
      <div class="ed-dialog" role="dialog" aria-modal="true" [attr.aria-label]="d.titleKey | transloco" (keydown.escape)="closeDialogs()">
        <header class="ed-head"><h2>{{ d.titleKey | transloco }}</h2></header>
        <div class="ed-body">
          <label class="ed-field">
            <span>{{ 'settings.templates.name' | transloco }}</span>
            <span class="tf-namefield">
              <input #nameInput type="text" autofocus [value]="name()" (input)="name.set(nameInput.value)" (keydown.enter)="submitName()" />{{ d.ext }}
            </span>
          </label>
          @if (d.withFolder) {
            <label class="ed-field">
              <span>{{ 'settings.templates.folder' | transloco }}</span>
              <select #target (change)="targetFolder.set(target.value)">
                @for (f of folders(); track f) { <option [value]="f" [selected]="f === targetFolder()">{{ f }}</option> }
              </select>
            </label>
          }
          @if (dialogError()) { <p class="ed-error" role="alert">{{ dialogError() }}</p> }
        </div>
        <footer class="ed-foot">
          <button type="button" class="btn-ghost" [disabled]="busy()" (click)="closeDialogs()">{{ 'settings.cancel' | transloco }}</button>
          <button type="button" class="btn-primary" [disabled]="busy() || !name().trim()" (click)="submitName()">{{ (busy() ? 'settings.saving' : 'settings.save') | transloco }}</button>
        </footer>
      </div>
    }

    @if (deleteDialog(); as d) {
      <div class="ed-backdrop" (click)="closeDialogs()"></div>
      <div class="ed-dialog" role="dialog" aria-modal="true" [attr.aria-label]="'settings.confirmTitle' | transloco" (keydown.escape)="closeDialogs()">
        <header class="ed-head"><h2>{{ 'settings.confirmTitle' | transloco }}</h2></header>
        <div class="ed-body">
          <p class="tf-confirm">{{ d.message }}</p>
          @if (dialogError()) { <p class="ed-error" role="alert">{{ dialogError() }}</p> }
        </div>
        <footer class="ed-foot">
          <button type="button" class="btn-ghost" autofocus [disabled]="busy()" (click)="closeDialogs()">{{ 'settings.cancel' | transloco }}</button>
          <button type="button" class="btn-primary danger" [disabled]="busy()" (click)="submitDelete()">{{ 'settings.delete' | transloco }}</button>
        </footer>
      </div>
    }

    <jl-document-preview [doc]="previewDoc()" [inlineContent]="previewContent()" (closed)="previewDoc.set(null)" />
  `,
  styleUrls: ['./finance-editor.css'],
  styles: [`
    :host { display: block; }
    .tf { display: grid; grid-template-columns: minmax(180px, 260px) 1fr; gap: 20px; }
    .tf.flat { grid-template-columns: 1fr; max-width: 720px; }
    .tf-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-bottom: 10px; min-height: 32px; }
    .tf-folder {
      display: flex; align-items: center; gap: 7px; width: 100%; padding: 6px 10px; text-align: left; overflow-wrap: anywhere;
      font: inherit; font-size: .88rem; color: var(--jl-ink); background: transparent; border: 0; border-radius: 7px; cursor: pointer;
    }
    .tf-folder:hover { background: var(--jl-surface-alt); }
    .tf-folder.sel { background: color-mix(in srgb, var(--jl-blue) 14%, transparent); color: var(--jl-blue); font-weight: 600; }
    .tf-files { min-width: 0; }
    .tf-file { display: flex; align-items: center; gap: 9px; padding: 5px 8px; border-bottom: 1px solid var(--jl-line); color: var(--jl-ink-soft); }
    .tf-file:hover { background: var(--jl-surface-alt); }
    .tf-name { flex: 1; min-width: 0; text-align: left; overflow-wrap: anywhere; font: inherit; font-size: .9rem; color: var(--jl-ink); background: none; border: 0; padding: 4px 0; cursor: pointer; }
    .tf-name:hover { color: var(--jl-blue); }
    .tf-actions { display: inline-flex; flex: none; }
    .tf-muted { color: var(--jl-ink-soft); font-size: .88rem; }
    .tf-error { margin-bottom: 12px; color: var(--jl-red); font-size: .86rem; }
    .tf-error p { margin: 0 0 4px; }
    .tf-confirm { margin: 0; font-size: .9rem; color: var(--jl-ink); overflow-wrap: anywhere; }
    .tf-namefield { display: flex; align-items: center; gap: 6px; }
    .tf-namefield input { flex: 1; min-width: 0; }
    .ed-hint { margin-top: 12px; }
    .icon-btn:disabled { opacity: .4; cursor: default; }
    .danger.icon-btn { color: var(--jl-red); }
    .btn-primary.danger { background: var(--jl-red); }
    @media (max-width: 1350px) { .tf { grid-template-columns: 1fr; } }
    @media (max-width: 560px) { .tf-file { flex-wrap: wrap; } .tf-name { flex-basis: 70%; } }
  `],
})
export class TemplateFilesComponent {
  private readonly api = inject(TemplateFilesService);
  private readonly transloco = inject(TranslocoService);

  readonly kind = input.required<TemplateKind>();

  protected readonly accept = ACCEPT;
  protected readonly icon = (name: string) => fileKindIcon(extOf(name).slice(1));
  protected readonly hasFolders = computed(() => this.kind() === 'documents');
  protected readonly renameKey = computed(() => this.hasFolders() ? 'settings.templates.renameMove' : 'settings.rename');

  protected readonly folders = signal<string[]>(['/']);
  protected readonly folder = signal('/');
  protected readonly files = signal<string[]>([]);
  protected readonly loading = signal(false);
  protected readonly loadError = signal(false);
  protected readonly busy = signal(false);
  protected readonly errors = signal<string[]>([]);

  protected readonly nameDialog = signal<NameDialog | null>(null);
  protected readonly deleteDialog = signal<DeleteDialog | null>(null);
  protected readonly name = signal('');
  protected readonly targetFolder = signal('/');
  protected readonly dialogError = signal('');

  protected readonly previewDoc = signal<PreviewDoc | null>(null);
  protected readonly previewContent = signal<string | null>(null);

  private listing?: Subscription;
  private replaceTarget = '';

  constructor() {
    // The settings screen reuses this component when switching between templates and letterheads.
    effect(() => {
      this.kind();
      untracked(() => {
        this.folder.set('/');
        this.errors.set([]);
        this.closeDialogs();
        this.previewDoc.set(null);
        this.reload();
      });
    });
  }

  protected depth(folder: string): number {
    return folder === '/' ? 0 : folder.split('/').length - 1;
  }

  protected baseName(folder: string): string {
    return folder.slice(folder.lastIndexOf('/') + 1);
  }

  protected open(folder: string): void {
    this.folder.set(folder);
    this.errors.set([]);
    this.loadFiles();
  }

  /** Reloads folders and files; falls back to the top level if the current folder is gone. */
  protected reload(): void {
    if (!this.hasFolders()) {
      this.folders.set(['/']);
      this.loadFiles();
      return;
    }
    this.listing?.unsubscribe();
    this.loading.set(true);
    this.loadError.set(false);
    this.listing = this.api.folders(this.kind()).subscribe({
      next: (rows) => {
        this.folders.set([...rows].sort(byPath));
        if (!rows.includes(this.folder())) { this.folder.set('/'); }
        this.loadFiles();
      },
      error: () => this.listFailed(),
    });
  }

  private loadFiles(): void {
    this.listing?.unsubscribe();
    this.loading.set(true);
    this.loadError.set(false);
    this.listing = this.api.files(this.kind(), this.folder()).subscribe({
      next: (rows) => { this.files.set(rows); this.loading.set(false); },
      error: () => this.listFailed(),
    });
  }

  private listFailed(): void {
    this.files.set([]);
    this.loading.set(false);
    this.loadError.set(true);
  }

  // ----- folders -----

  protected newFolder(): void {
    const parent = this.folder();
    this.openNameDialog('', {
      titleKey: 'settings.templates.newFolder', ext: '', withFolder: false,
      run: (name) => this.api.addFolder(this.kind(), parent, name),
      after: (name) => childPath(parent, name),
    });
  }

  protected renameFolder(): void {
    const folder = this.folder();
    const parent = folder.slice(0, folder.lastIndexOf('/')) || '/';
    this.openNameDialog(this.baseName(folder), {
      titleKey: 'settings.templates.renameFolder', ext: '', withFolder: false,
      run: (name) => this.api.renameFolder(this.kind(), folder, name),
      after: (name) => childPath(parent, name),
    });
  }

  protected askDeleteFolder(): void {
    const folder = this.folder();
    this.dialogError.set('');
    this.deleteDialog.set({
      message: this.transloco.translate('settings.templates.confirmDeleteFolder', { name: folder }),
      run: () => this.api.deleteFolder(this.kind(), folder),
      after: folder.slice(0, folder.lastIndexOf('/')) || '/',
    });
  }

  // ----- templates -----

  protected newFile(ext: '.odt' | '.ods'): void {
    const folder = this.folder();
    this.openNameDialog('', {
      titleKey: ext === '.odt' ? 'settings.templates.newText' : 'settings.templates.newSheet', ext, withFolder: false,
      run: (name) => this.api.createFromMaster(this.kind(), folder, name),
    });
  }

  protected rename(file: string): void {
    const folder = this.folder();
    this.openNameDialog(stem(file), {
      titleKey: this.renameKey(), ext: extOf(file), withFolder: this.hasFolders(),
      run: (name, target) => this.api.move(this.kind(), folder, file, target, name),
    });
  }

  protected copy(file: string): void {
    const folder = this.folder();
    this.openNameDialog(this.transloco.translate('settings.templates.copyName', { name: stem(file) }), {
      titleKey: 'settings.templates.copy', ext: extOf(file), withFolder: this.hasFolders(),
      run: (name, target) => this.api.copy(this.kind(), folder, file, target, name),
    });
  }

  protected askDelete(file: string): void {
    const folder = this.folder();
    this.dialogError.set('');
    this.deleteDialog.set({
      message: this.transloco.translate('settings.templates.confirmDelete', { name: file }),
      run: () => this.api.deleteFile(this.kind(), folder, file),
    });
  }

  /** Uploads the files one after the other; a failing one does not stop the rest. */
  protected upload(picker: HTMLInputElement): void {
    const files = Array.from(picker.files ?? []);
    picker.value = '';
    const folder = this.folder();
    if (!files.length) { return; }
    this.write(from(files).pipe(
      concatMap((f): Observable<string> => {
        if (!ACCEPT.split(',').includes(extOf(f.name).toLowerCase())) {
          return of(this.transloco.translate<string>('settings.templates.badType', { name: f.name }));
        }
        return readBase64(f).pipe(
          concatMap((b64) => this.api.upload(this.kind(), folder, f.name, b64)),
          map(() => ''),
          catchError((e: unknown) => of(`${f.name}: ${this.message(e)}`)),
        );
      }),
    ));
  }

  protected pickReplacement(file: string, picker: HTMLInputElement): void {
    this.replaceTarget = file;
    picker.accept = extOf(file);
    picker.click();
  }

  protected replace(picker: HTMLInputElement): void {
    const file = picker.files?.[0];
    picker.value = '';
    const name = this.replaceTarget;
    const folder = this.folder();
    if (!file) { return; }
    if (extOf(file.name).toLowerCase() !== extOf(name).toLowerCase()) {
      this.errors.set([this.transloco.translate('settings.templates.otherType', { name, ext: extOf(name) })]);
      return;
    }
    this.write(readBase64(file).pipe(
      concatMap((b64) => this.api.replaceContent(this.kind(), folder, name, b64)),
      map(() => ''),
      catchError((e: unknown) => of(`${name}: ${this.message(e)}`)),
    ));
  }

  protected download(file: string): void {
    this.errors.set([]);
    this.api.content(this.kind(), this.folder(), file).subscribe({
      next: (b64) => saveFile(file, b64),
      error: (e: unknown) => this.errors.set([`${file}: ${this.message(e)}`]),
    });
  }

  protected preview(file: string): void {
    this.errors.set([]);
    this.api.preview(this.kind(), this.folder(), file).subscribe({
      next: (p) => {
        const pdf = p.kind === 'pdf' && !!p.base64content;
        // The overlay downloads what it shows, so its name carries the extension of the preview.
        this.previewContent.set(pdf ? p.base64content! : textToBase64(p.text ?? ''));
        this.previewDoc.set({ id: file, name: `${stem(file)}${pdf ? '.pdf' : '.txt'}`, ext: pdf ? 'PDF' : 'TXT' });
      },
      error: (e: unknown) => this.errors.set([`${file}: ${this.message(e)}`]),
    });
  }

  // ----- dialogs -----

  private openNameDialog(name: string, dialog: NameDialog): void {
    this.name.set(name);
    this.targetFolder.set(this.folder());
    this.dialogError.set('');
    this.nameDialog.set(dialog);
  }

  protected closeDialogs(): void {
    if (this.busy()) { return; }
    this.nameDialog.set(null);
    this.deleteDialog.set(null);
  }

  protected submitName(): void {
    const d = this.nameDialog();
    const name = this.name().trim();
    if (d && name) {
      this.submit(d.run(name + d.ext, this.targetFolder()), d.after?.(name));
    }
  }

  protected submitDelete(): void {
    const d = this.deleteDialog();
    if (d) { this.submit(d.run(), d.after); }
  }

  private submit(request: Observable<unknown>, folderAfter?: string): void {
    if (this.busy()) { return; }
    this.busy.set(true);
    this.dialogError.set('');
    this.errors.set([]);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.closeDialogs();
        if (folderAfter) { this.folder.set(folderAfter); }
        this.reload();
      },
      error: (e: unknown) => { this.busy.set(false); this.dialogError.set(this.message(e)); },
    });
  }

  /** Runs writes that report '' or an error text each, then shows the errors and reloads the list. */
  private write(results: Observable<string>): void {
    this.busy.set(true);
    this.errors.set([]);
    results.pipe(toArray()).subscribe((messages) => {
      this.busy.set(false);
      this.errors.set(messages.filter(Boolean));
      this.loadFiles();
    });
  }

  private message(e: unknown): string {
    const status = e instanceof HttpErrorResponse ? e.status : 0;
    const key = status === 409 ? 'exists' : status === 404 ? 'missing' : status === 400 ? 'invalid' : 'failed';
    return this.transloco.translate(`settings.templates.error.${key}`);
  }
}

/** Parents directly before their children, siblings alphabetically. */
function byPath(a: string, b: string): number {
  const x = a.split('/').filter(Boolean);
  const y = b.split('/').filter(Boolean);
  for (let i = 0; i < Math.min(x.length, y.length); i++) {
    const c = x[i].localeCompare(y[i]);
    if (c) { return c; }
  }
  return x.length - y.length;
}

function childPath(parent: string, name: string): string {
  return parent === '/' ? `/${name}` : `${parent}/${name}`;
}

function extOf(name: string): string {
  const dot = name.lastIndexOf('.');
  return dot > 0 ? name.slice(dot) : '';
}

function stem(name: string): string {
  return name.slice(0, name.length - extOf(name).length);
}

function readBase64(file: File): Observable<string> {
  return new Observable((observer) => {
    const reader = new FileReader();
    reader.onload = () => {
      const url = reader.result as string;
      observer.next(url.slice(url.indexOf(',') + 1));
      observer.complete();
    };
    reader.onerror = () => observer.error(reader.error);
    reader.readAsDataURL(file);
  });
}

function saveFile(name: string, base64: string): void {
  const url = URL.createObjectURL(new Blob([base64ToBytes(base64)], { type: mimeOf(extOf(name).slice(1)) }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
