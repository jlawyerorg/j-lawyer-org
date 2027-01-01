import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { AuthService } from '../core/auth/auth.service';
import { IconComponent } from '../shared/icon.component';
import { TagDefinition, TagEntityType } from '../shared/tag-definition.models';
import { TagDefinitionService, TagMove } from '../shared/tag-definition.service';
import { TagDefinitionEditorComponent, TagDraft } from './tag-definition-editor.component';
import { tagErrorMessage } from './tag-error';

/**
 * Editor for the simple tags (Etiketten) of one entity type with name and color, in display order,
 * which can be changed by moving tags up and down. Tags already assigned are left alone when a definition
 * is renamed or removed. Adds and changes need `createOptionGroupRole`, removals `deleteOptionGroupRole`.
 */
@Component({
  selector: 'jl-simple-tags',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, TagDefinitionEditorComponent],
  template: `
    <div class="st">
      @if (!canEdit()) { <p class="st-hint">{{ 'settings.readOnlyHint' | transloco }}</p> }
      @if (canEdit()) {
        <button type="button" class="btn-primary st-new" (click)="openEditor(null)">
          <jl-icon name="plus" [size]="15" /><span>{{ 'settings.tags.newTag' | transloco }}</span>
        </button>
      }
      @if (opError()) { <p class="st-error">{{ opError() }}</p> }

      @if (loading()) {
        <p class="st-muted">{{ 'settings.loading' | transloco }}</p>
      } @else if (loadError()) {
        <p class="st-error">{{ 'settings.loadError' | transloco }}</p>
      } @else if (tags().length === 0) {
        <p class="st-muted">{{ 'settings.empty' | transloco }}</p>
      } @else {
        <ul class="st-list">
          @for (t of tags(); track t.id) {
            <li class="st-row">
              <span class="st-swatch" [class.none]="!t.color" [style.background]="t.color"></span>
              <span class="st-name">{{ t.name }}</span>
              @if (canEdit()) {
                <button type="button" class="icon-btn" [disabled]="$first" (click)="move(t, 'up')" [title]="'settings.tags.moveUp' | transloco" [attr.aria-label]="'settings.tags.moveUp' | transloco">
                  <jl-icon name="chevron-up" [size]="15" />
                </button>
                <button type="button" class="icon-btn" [disabled]="$last" (click)="move(t, 'down')" [title]="'settings.tags.moveDown' | transloco" [attr.aria-label]="'settings.tags.moveDown' | transloco">
                  <jl-icon name="chevron-down" [size]="15" />
                </button>
                <button type="button" class="icon-btn" (click)="openEditor(t)" [attr.aria-label]="'settings.tags.edit' | transloco">
                  <jl-icon name="edit" [size]="15" />
                </button>
              }
              @if (canDelete()) {
                <button type="button" class="icon-btn danger" [disabled]="busy()" (click)="remove(t)" [attr.aria-label]="'settings.delete' | transloco">
                  <jl-icon name="trash" [size]="15" />
                </button>
              }
            </li>
          }
        </ul>
      }
    </div>

    @if (editorOpen()) {
      <jl-tag-definition-editor [titleKey]="edited() ? 'settings.tags.edit' : 'settings.tags.newTag'" textKey="settings.mvTags.tagName"
                                [draft]="draft()" [withColor]="true" [saving]="saving()" [error]="saveError()"
                                (save)="onSave($event)" (close)="editorOpen.set(false)" />
    }
  `,
  styles: [`
    :host { display: block; }
    .st { max-width: 620px; }
    .st-hint { margin: 0 0 12px; font-size: .82rem; color: #b26a00; }
    .st-muted { color: var(--jl-ink-soft); font-size: .88rem; }
    .st-error { color: var(--jl-red); font-size: .84rem; margin: 0 0 10px; }
    .st-new { display: inline-flex; align-items: center; gap: 6px; margin-bottom: 14px; }
    .st-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 4px; }
    .st-row { display: flex; align-items: center; gap: 8px; padding: 6px 8px; border: 1px solid var(--jl-line); border-radius: 8px; background: var(--jl-surface); }
    .st-row:hover { border-color: var(--jl-line-strong); }
    .st-swatch { flex: 0 0 auto; width: 14px; height: 14px; border-radius: 4px; border: 1px solid var(--jl-line-strong); }
    .st-swatch.none { border-style: dashed; }
    .st-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: .9rem; color: var(--jl-ink); }
    .icon-btn:disabled { opacity: .5; cursor: default; }
    .icon-btn.danger:hover:not(:disabled) { color: var(--jl-red); }
  `],
  styleUrls: ['./finance-editor.css'],
})
export class SimpleTagsComponent {
  private readonly api = inject(TagDefinitionService);
  private readonly auth = inject(AuthService);
  private readonly transloco = inject(TranslocoService);

  readonly entityType = input.required<TagEntityType>();

  protected readonly tags = signal<TagDefinition[]>([]);
  protected readonly loading = signal(false);
  protected readonly loadError = signal(false);
  protected readonly busy = signal(false);
  protected readonly opError = signal<string | null>(null);

  protected readonly editorOpen = signal(false);
  protected readonly edited = signal<TagDefinition | null>(null);
  protected readonly draft = computed<TagDraft | null>(() => {
    const t = this.edited();
    return t ? { text: t.name, color: t.color ?? null } : null;
  });
  protected readonly saving = signal(false);
  protected readonly saveError = signal<string | null>(null);

  protected readonly canEdit = computed(() => this.auth.hasRole('createOptionGroupRole'));
  protected readonly canDelete = computed(() => this.auth.hasRole('deleteOptionGroupRole'));

  constructor() {
    // The component instance is reused across the address/case/document sections.
    effect(() => {
      this.entityType();
      this.editorOpen.set(false);
      this.opError.set(null);
      this.reload();
    });
  }

  private reload(): void {
    const entityType = this.entityType();
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list(entityType).subscribe({
      next: (rows) => {
        if (entityType !== this.entityType()) { return; }
        this.tags.set(rows.filter((t) => !t.listTag));
        this.loading.set(false);
      },
      error: () => {
        if (entityType !== this.entityType()) { return; }
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected openEditor(t: TagDefinition | null): void {
    this.edited.set(t);
    this.saveError.set(null);
    this.editorOpen.set(true);
  }

  protected onSave(d: TagDraft): void {
    const t = this.edited();
    const tag = { name: t?.name === d.text ? null : d.text, color: d.color };
    const request: Observable<unknown> = t
      ? this.api.update(this.entityType(), t.id, tag, false)
      : this.api.create(this.entityType(), false, tag);
    this.saving.set(true);
    this.saveError.set(null);
    this.opError.set(null);
    request.subscribe({
      next: () => { this.saving.set(false); this.editorOpen.set(false); this.reload(); },
      error: (e: HttpErrorResponse) => { this.saving.set(false); this.saveError.set(this.msg(e)); },
    });
  }

  /** Shows the new order right away, without the loading state, so that a tag can be moved several times in a row. */
  protected move(t: TagDefinition, direction: TagMove): void {
    if (this.busy()) { return; }
    const entityType = this.entityType();
    this.busy.set(true);
    this.opError.set(null);
    this.api.move(entityType, t.id, direction).subscribe({
      next: (rows) => {
        this.busy.set(false);
        if (entityType === this.entityType()) { this.tags.set(rows.filter((r) => !r.listTag)); }
      },
      error: (e: HttpErrorResponse) => { this.busy.set(false); this.opError.set(this.msg(e)); },
    });
  }

  protected remove(t: TagDefinition): void {
    if (this.busy() || !confirm(this.transloco.translate('settings.tags.confirmDelete', { name: t.name }))) { return; }
    this.busy.set(true);
    this.opError.set(null);
    this.api.remove(this.entityType(), t.id, false).subscribe({
      next: () => { this.busy.set(false); this.reload(); },
      error: (e: HttpErrorResponse) => { this.busy.set(false); this.opError.set(this.msg(e)); },
    });
  }

  private msg(e: HttpErrorResponse): string {
    return tagErrorMessage(e) || this.transloco.translate('settings.saveError');
  }
}
