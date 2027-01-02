import { ChangeDetectionStrategy, Component, inject, input, OnInit, output, signal, viewChild } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { catchError, forkJoin, map, Observable, of, switchMap } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { textToBase64 } from '../shared/document-preview.models';
import { HtmlEditorComponent } from '../shared/html-editor.component';
import { TagDefinitionService } from '../shared/tag-definition.service';
import { CasesService } from './cases.service';
import { FolderOption } from './document-actions.component';
import { uniqueFileName } from './send-filing.util';

/**
 * Creates a note as an HTML document of the case (desktop: AddNoteFrame), optionally with a tag
 * for the case and the document and a calendar entry, which is edited by the parent afterwards.
 */
@Component({
  selector: 'jl-note-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, HtmlEditorComponent],
  template: `
    <div class="ed-backdrop"></div>
    <div class="ed-dialog nd" role="dialog" aria-modal="true" [attr.aria-label]="'akten.newNote.title' | transloco" (keydown.escape)="close()">
      <header class="ed-head"><h2>{{ 'akten.newNote.title' | transloco }}</h2></header>
      <div class="ed-body">
        <div class="cols">
          <label class="ed-field"><span>{{ 'akten.newNote.fileName' | transloco }}</span>
            <input #fn type="text" [value]="fileName()" [disabled]="busy()" (input)="fileName.set(fn.value)" /></label>
          <label class="ed-field"><span>{{ 'akten.docs.targetFolder' | transloco }}</span>
            <select #fo [disabled]="busy()" (change)="folderId.set(fo.value)">
              @for (f of folders(); track f.id) { <option [value]="f.id" [selected]="f.id === folderId()">{{ f.isRoot ? ('akten.docs.rootFolder' | transloco) : f.name }}</option> }
            </select></label>
        </div>
        <div class="editor"><jl-html-editor [draft]="draft()" [embedded]="true" /></div>
        <div class="cols">
          <label class="ed-field"><span>{{ 'akten.newNote.caseTag' | transloco }}</span>
            <select #ct [disabled]="busy()" (change)="caseTag.set(ct.value)">
              <option value="">{{ 'akten.newNote.noTag' | transloco }}</option>
              @for (t of caseTags(); track t) { <option [value]="t">{{ t }}</option> }
            </select></label>
          <label class="ed-field"><span>{{ 'akten.newNote.documentTag' | transloco }}</span>
            <select #dt [disabled]="busy()" (change)="documentTag.set(dt.value)">
              <option value="">{{ 'akten.newNote.noTag' | transloco }}</option>
              @for (t of documentTags(); track t) { <option [value]="t">{{ t }}</option> }
            </select></label>
        </div>
        <label class="check"><input #fu type="checkbox" [checked]="followUp()" [disabled]="busy()" (change)="followUp.set(fu.checked)" /> {{ 'akten.newNote.followUp' | transloco }}</label>
        @if (error()) { <p class="ed-error" role="alert">{{ 'akten.newNote.error' | transloco }}</p> }
      </div>
      <footer class="ed-foot">
        <button type="button" class="btn-ghost" [disabled]="busy()" (click)="close()">{{ 'akten.editor.cancel' | transloco }}</button>
        <button type="button" class="btn-primary" [disabled]="busy() || !fileName().trim()" (click)="submit()">{{ 'akten.newNote.create' | transloco }}</button>
      </footer>
    </div>
  `,
  styleUrls: ['../settings/finance-editor.css'],
  styles: [`
    .nd { width: min(900px, calc(100vw - 32px)); height: calc(100vh - 48px); }
    .ed-body { flex: 1 1 auto; display: flex; flex-direction: column; }
    .cols { display: flex; flex-wrap: wrap; gap: 12px; }
    .cols > * { flex: 1 1 200px; }
    .editor { flex: 1 1 260px; min-height: 260px; border: 1px solid var(--jl-line-strong); border-radius: 8px; overflow: hidden; }
    .check { display: flex; align-items: center; gap: 8px; font-size: .88rem; }
  `],
})
export class NoteDialogComponent implements OnInit {
  readonly caseId = input.required<string>();
  /** File number and name of the case, for the head of the note. */
  readonly caseTitle = input('');
  readonly folders = input<FolderOption[]>([]);
  readonly initialFolderId = input('');
  readonly existingNames = input<string[]>([]);
  /** The note is stored; `followUp` if a calendar entry shall be created for it. */
  readonly created = output<{ followUp: boolean }>();
  readonly closed = output<void>();

  private readonly cases = inject(CasesService);
  private readonly tags = inject(TagDefinitionService);
  private readonly auth = inject(AuthService);
  private readonly transloco = inject(TranslocoService);
  private readonly editor = viewChild.required(HtmlEditorComponent);

  protected readonly fileName = signal('');
  protected readonly folderId = signal('');
  protected readonly draft = signal('');
  protected readonly caseTags = signal<string[]>([]);
  protected readonly documentTags = signal<string[]>([]);
  protected readonly caseTag = signal('');
  protected readonly documentTag = signal('');
  protected readonly followUp = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal(false);

  ngOnInit(): void {
    this.folderId.set(this.initialFolderId());
    const now = new Date();
    // sv: yyyy-MM-dd HH:mm in local time
    const stamp = now.toLocaleString('sv', { dateStyle: 'short', timeStyle: 'short' }).replace(' ', '_').replace(':', '-');
    this.fileName.set(`${stamp}_${this.transloco.translate('akten.newNote.name')}`);
    const date = now.toLocaleString(this.transloco.getActiveLang(), { dateStyle: 'medium', timeStyle: 'short' });
    const head = [this.caseTitle(), this.transloco.translate('akten.newNote.head', { date }), this.transloco.translate('akten.newNote.user', { user: this.auth.user()?.username ?? '' })];
    this.draft.set(`<p><strong>${head.map(escape).join('<br>')}</strong></p><hr><p></p>`);
    this.tags.configured('case').subscribe((t) => this.caseTags.set(t.simpleNames));
    this.tags.configured('document').subscribe((t) => this.documentTags.set(t.simpleNames));
  }

  protected submit(): void {
    if (this.busy()) { return; }
    this.busy.set(true);
    this.error.set(false);
    const name = this.fileName().trim().replace(/[\\/:*?"<>|]+/g, '_');
    const unique = uniqueFileName(/\.html?$/i.test(name) ? name : `${name}.html`, new Set(this.existingNames().map((n) => n.toLowerCase())));
    const folder = this.folders().find((f) => f.id === this.folderId() && !f.isRoot)?.id;
    this.cases.uploadDocument(this.caseId(), unique, textToBase64(this.editor().html()), folder).pipe(
      switchMap((doc) => forkJoin([
        this.caseTag() ? succeeds(this.cases.addTag(this.caseId(), this.caseTag())) : of(true),
        this.documentTag() ? succeeds(this.cases.addDocumentTag(doc.id, this.documentTag())) : of(true),
      ])),
    ).subscribe({
      next: (tagged) => {
        // the note itself is stored, trying again would create a second one
        if (tagged.includes(false)) { alert(this.transloco.translate('akten.newNote.tagError')); }
        this.created.emit({ followUp: this.followUp() });
      },
      error: () => { this.busy.set(false); this.error.set(true); },
    });
  }

  protected close(): void {
    if (this.busy() || (this.editor().changed() && !confirm(this.transloco.translate('akten.newNote.discard')))) { return; }
    this.closed.emit();
  }
}

function succeeds(work: Observable<unknown>): Observable<boolean> {
  return work.pipe(map(() => true), catchError(() => of(false)));
}

function escape(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}
