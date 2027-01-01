import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { AuthService } from '../core/auth/auth.service';
import { IconComponent } from '../shared/icon.component';
import { TagDefinition, TagEntityType, TagValue } from '../shared/tag-definition.models';
import { TagDefinitionService, TagMove } from '../shared/tag-definition.service';
import { TagDefinitionEditorComponent, TagDraft } from './tag-definition-editor.component';
import { tagErrorMessage } from './tag-error';

/** The open dialog: a list tag or one of its values (with color). */
interface TagModal { titleKey: string; textKey: string; draft: TagDraft | null; kind: 'tag' | 'value'; run: (d: TagDraft) => Observable<{ id: string }>; }

/**
 * Editor for multi-value tags (Listenetiketten) of one entity type (case/address/document): a list of
 * tags on the left, whose order can be changed by moving them up and down, and the selected tag's allowed
 * values with their color on the right. Supports creating, changing and removing tags and values. Removals and
 * renames cascade to tags already attached to entities (server-side). Adds, renames and moves need
 * `createOptionGroupRole`, removals `deleteOptionGroupRole`.
 */
@Component({
  selector: 'jl-multi-value-tags',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent, TagDefinitionEditorComponent],
  template: `
    <div class="mv">
      @if (!canCreate() && !canDelete()) { <p class="mv-hint">{{ 'settings.readOnlyHint' | transloco }}</p> }
      @if (opError()) { <p class="mv-error">{{ opError() }}</p> }

      @if (loading()) {
        <p class="mv-muted">{{ 'settings.loading' | transloco }}</p>
      } @else if (loadError()) {
        <p class="mv-error">{{ 'settings.loadError' | transloco }}</p>
      } @else {
        <div class="mv-grid">
          <div class="mv-col">
            @if (canCreate()) {
              <button type="button" class="btn-primary mv-new" (click)="openNewTag()">
                <jl-icon name="plus" [size]="15" /><span>{{ 'settings.mvTags.newTag' | transloco }}</span>
              </button>
            }
            @if (tags().length === 0) {
              <p class="mv-muted">{{ 'settings.empty' | transloco }}</p>
            } @else {
              <ul class="mv-list">
                @for (t of tags(); track t.id) {
                  <li class="mv-row" [class.sel]="selectedId() === t.id" (click)="selectedId.set(t.id)">
                    <span class="mv-name">{{ t.name }}</span>
                    @if (canCreate()) {
                      <button type="button" class="icon-btn" [disabled]="$first" (click)="move(t, 'up'); $event.stopPropagation()" [title]="'settings.tags.moveUp' | transloco" [attr.aria-label]="'settings.tags.moveUp' | transloco">
                        <jl-icon name="chevron-up" [size]="14" />
                      </button>
                      <button type="button" class="icon-btn" [disabled]="$last" (click)="move(t, 'down'); $event.stopPropagation()" [title]="'settings.tags.moveDown' | transloco" [attr.aria-label]="'settings.tags.moveDown' | transloco">
                        <jl-icon name="chevron-down" [size]="14" />
                      </button>
                      <button type="button" class="icon-btn" (click)="openEditTag(t); $event.stopPropagation()" [attr.aria-label]="'settings.mvTags.editTag' | transloco">
                        <jl-icon name="edit" [size]="14" />
                      </button>
                    }
                    @if (canDelete()) {
                      <button type="button" class="icon-btn danger" [disabled]="busy()" (click)="removeTag(t); $event.stopPropagation()" [attr.aria-label]="'settings.delete' | transloco">
                        <jl-icon name="trash" [size]="14" />
                      </button>
                    }
                  </li>
                }
              </ul>
            }
          </div>

          <div class="mv-col">
            @if (selected(); as t) {
              <div class="mv-vhead">
                <h3>{{ 'settings.mvTags.values' | transloco }} — {{ t.name }}</h3>
                @if (canCreate()) {
                  <button type="button" class="btn-sm" (click)="openAddValue(t)">{{ 'settings.mvTags.addValue' | transloco }}</button>
                }
              </div>
              @if (t.values.length === 0) {
                <p class="mv-muted">{{ 'settings.empty' | transloco }}</p>
              } @else {
                <ul class="mv-list">
                  @for (v of t.values; track v.id) {
                    <li class="mv-row">
                      <span class="mv-swatch" [class.none]="!v.color" [style.background]="v.color"></span>
                      <span class="mv-name">{{ v.value }}</span>
                      @if (canCreate()) {
                        <button type="button" class="icon-btn" (click)="openEditValue(t, v)" [attr.aria-label]="'settings.mvTags.editValue' | transloco">
                          <jl-icon name="edit" [size]="14" />
                        </button>
                      }
                      @if (canDelete()) {
                        <button type="button" class="icon-btn danger" [disabled]="busy()" (click)="removeValue(t, v)" [attr.aria-label]="'settings.delete' | transloco">
                          <jl-icon name="trash" [size]="14" />
                        </button>
                      }
                    </li>
                  }
                </ul>
              }
            } @else {
              <p class="mv-muted">{{ 'settings.mvTags.selectTag' | transloco }}</p>
            }
          </div>
        </div>
      }
    </div>

    @if (modal(); as m) {
      <jl-tag-definition-editor [titleKey]="m.titleKey" [textKey]="m.textKey" [draft]="m.draft"
                                [withColor]="m.kind === 'value'"
                                [saving]="saving()" [error]="modalError()" (save)="onSave(m, $event)" (close)="modal.set(null)" />
    }
  `,
  styles: [`
    :host { display: block; }
    .mv { max-width: 760px; }
    .mv-hint { margin: 0 0 12px; font-size: .82rem; color: #b26a00; }
    .mv-muted { color: var(--jl-ink-soft); font-size: .88rem; }
    .mv-error { color: var(--jl-red); font-size: .84rem; margin: 0 0 10px; }
    .mv-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
    .mv-new { margin-bottom: 10px; }
    .mv-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 4px; }
    .mv-row { display: flex; align-items: center; gap: 8px; padding: 8px 11px; border: 1px solid var(--jl-line);
      border-radius: 8px; background: var(--jl-surface); cursor: pointer; }
    .mv-row:hover { border-color: var(--jl-line-strong); }
    .mv-row.sel { border-color: var(--jl-blue); background: color-mix(in srgb, var(--jl-blue) 8%, transparent); }
    .mv-name { flex: 1 1 auto; font-size: .9rem; color: var(--jl-ink); }
    .mv-swatch { flex: 0 0 auto; width: 14px; height: 14px; border-radius: 4px; border: 1px solid var(--jl-line-strong); }
    .mv-swatch.none { border-style: dashed; }
    .mv-vhead { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 10px; }
    .mv-vhead h3 { margin: 0; font-size: .9rem; font-weight: 700; color: var(--jl-ink); }
    .icon-btn:disabled { opacity: .5; cursor: default; }
    .icon-btn.danger { color: var(--jl-red); }
    .btn-sm { font: inherit; font-size: .82rem; padding: 6px 12px; border: 1px solid var(--jl-line-strong);
      border-radius: 8px; background: var(--jl-surface); color: var(--jl-ink); cursor: pointer; }
    .btn-sm:hover { border-color: var(--jl-blue); color: var(--jl-blue); }
    @media (max-width: 620px) { .mv-grid { grid-template-columns: 1fr; } }
  `],
  styleUrls: ['./finance-editor.css'],
})
export class MultiValueTagsComponent {
  private readonly api = inject(TagDefinitionService);
  private readonly auth = inject(AuthService);
  private readonly transloco = inject(TranslocoService);

  readonly entityType = input.required<TagEntityType>();

  protected readonly tags = signal<TagDefinition[]>([]);
  protected readonly loading = signal(false);
  protected readonly loadError = signal(false);
  protected readonly busy = signal(false);
  protected readonly opError = signal<string | null>(null);
  protected readonly selectedId = signal<string | null>(null);
  protected readonly selected = computed(() => this.tags().find((t) => t.id === this.selectedId()) ?? null);

  protected readonly modal = signal<TagModal | null>(null);
  protected readonly modalError = signal<string | null>(null);
  protected readonly saving = signal(false);

  protected readonly canCreate = computed(() => this.auth.hasRole('createOptionGroupRole'));
  protected readonly canDelete = computed(() => this.auth.hasRole('deleteOptionGroupRole'));

  constructor() {
    // Reload whenever the entity type changes — the component instance is reused across the
    // address/case/document sections (same @case), so we react to the input rather than ngOnInit.
    effect(() => {
      this.entityType();
      this.selectedId.set(null);
      this.modal.set(null);
      this.opError.set(null);
      this.reload();
    });
  }

  private reload(select?: string): void {
    const entityType = this.entityType();
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list(entityType).subscribe({
      next: (rows) => {
        if (entityType !== this.entityType()) { return; }
        this.tags.set(rows.filter((t) => t.listTag));
        const want = select ?? this.selectedId();
        this.selectedId.set((this.tags().find((t) => t.id === want) ?? this.tags()[0])?.id ?? null);
        this.loading.set(false);
      },
      error: () => {
        if (entityType !== this.entityType()) { return; }
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected openNewTag(): void {
    this.open({
      titleKey: 'settings.mvTags.newTag', textKey: 'settings.mvTags.tagName', kind: 'tag', draft: null,
      run: (d) => this.api.create(this.entityType(), true, { name: d.text, color: null }),
    });
  }

  protected openEditTag(t: TagDefinition): void {
    this.open({
      titleKey: 'settings.mvTags.editTag', textKey: 'settings.mvTags.tagName', kind: 'tag',
      draft: { text: t.name, color: null },
      run: (d) => this.api.update(this.entityType(), t.id, { name: d.text === t.name ? null : d.text, color: null }, true),
    });
  }

  protected openAddValue(t: TagDefinition): void {
    this.open({
      titleKey: 'settings.mvTags.addValue', textKey: 'settings.mvTags.value', kind: 'value', draft: null,
      run: (d) => this.api.addValue(this.entityType(), t.id, { value: d.text, color: d.color }),
    });
  }

  protected openEditValue(t: TagDefinition, v: TagValue): void {
    this.open({
      titleKey: 'settings.mvTags.editValue', textKey: 'settings.mvTags.value', kind: 'value',
      draft: { text: v.value, color: v.color ?? null },
      run: (d) => this.api.updateValue(this.entityType(), t.id, v.id, { value: d.text === v.value ? null : d.text, color: d.color }, true),
    });
  }

  private open(modal: TagModal): void {
    this.modalError.set(null);
    this.modal.set(modal);
  }

  protected onSave(m: TagModal, d: TagDraft): void {
    this.saving.set(true);
    this.modalError.set(null);
    this.opError.set(null);
    m.run(d).subscribe({
      next: (saved) => { this.saving.set(false); this.modal.set(null); this.reload(m.kind === 'tag' ? saved.id : undefined); },
      error: (e: HttpErrorResponse) => { this.saving.set(false); this.modalError.set(this.msg(e)); },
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
        if (entityType === this.entityType()) { this.tags.set(rows.filter((r) => r.listTag)); }
      },
      error: (e: HttpErrorResponse) => { this.busy.set(false); this.opError.set(this.msg(e)); },
    });
  }

  protected removeTag(t: TagDefinition): void {
    if (this.busy() || !confirm(this.transloco.translate('settings.mvTags.confirmDeleteTag', { name: t.name }))) { return; }
    this.mutate(this.api.remove(this.entityType(), t.id, true));
  }

  protected removeValue(t: TagDefinition, v: TagValue): void {
    if (this.busy() || !confirm(this.transloco.translate('settings.mvTags.confirmDeleteValue', { name: v.value }))) { return; }
    this.mutate(this.api.removeValue(this.entityType(), t.id, v.id, true));
  }

  private mutate(req: Observable<unknown>): void {
    this.busy.set(true);
    this.opError.set(null);
    req.subscribe({
      next: () => { this.busy.set(false); this.reload(); },
      error: (e: HttpErrorResponse) => { this.busy.set(false); this.opError.set(this.msg(e)); },
    });
  }

  private msg(e: HttpErrorResponse): string {
    return tagErrorMessage(e) || this.transloco.translate('settings.saveError');
  }
}
