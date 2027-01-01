import { ChangeDetectionStrategy, Component, input, OnInit, output, signal } from '@angular/core';
import { TranslocoModule } from '@jsverse/transloco';
import { TagColorPickerComponent } from './tag-color-picker.component';

/** What the dialog edits: a name (or value), and depending on the kind a sort value and a color. */
export interface TagDraft {
  text: string;
  sortValue: number | null;
  color: string | null;
}

/** Modal for a simple tag (name, sort value, color), a list tag (name, sort value) or a value of one (value, color). */
@Component({
  selector: 'jl-tag-definition-editor',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, TagColorPickerComponent],
  template: `
    <div class="ed-backdrop" (click)="cancel()"></div>
    <div class="ed-dialog" role="dialog" aria-modal="true">
      <header class="ed-head"><h2>{{ titleKey() | transloco }}</h2></header>
      <div class="ed-body">
        <label class="ed-field">
          <span>{{ textKey() | transloco }}</span>
          <input type="text" [value]="text()" (input)="text.set($any($event.target).value)" (keydown.enter)="submit()" autofocus />
        </label>
        @if (withSortValue()) {
          <label class="ed-field">
            <span>{{ 'settings.tags.sortValue' | transloco }}</span>
            <input type="number" step="1" [value]="sortValue()" (input)="sortValue.set($any($event.target).value)" (keydown.enter)="submit()" />
          </label>
          <p class="ed-hint">{{ 'settings.tags.sortValueHint' | transloco }}</p>
        }
        @if (withColor()) { <jl-tag-color-picker [color]="color()" (colorChange)="color.set($event)" /> }
        @if (error()) { <p class="ed-error">{{ error() }}</p> }
      </div>
      <footer class="ed-foot">
        <button type="button" class="btn-ghost" [disabled]="saving()" (click)="cancel()">{{ 'settings.cancel' | transloco }}</button>
        <button type="button" class="btn-primary" [disabled]="saving() || !text().trim()" (click)="submit()">
          {{ (saving() ? 'settings.saving' : 'settings.save') | transloco }}
        </button>
      </footer>
    </div>
  `,
  styleUrl: './finance-editor.css',
})
export class TagDefinitionEditorComponent implements OnInit {
  readonly titleKey = input.required<string>();
  readonly textKey = input.required<string>();
  readonly draft = input<TagDraft | null>(null);
  readonly withSortValue = input(false);
  readonly withColor = input(false);
  readonly saving = input(false);
  readonly error = input<string | null>(null);
  readonly save = output<TagDraft>();
  readonly close = output<void>();

  protected readonly text = signal('');
  protected readonly sortValue = signal('');
  protected readonly color = signal<string | null>(null);

  ngOnInit(): void {
    const d = this.draft();
    if (d) {
      this.text.set(d.text);
      this.sortValue.set(d.sortValue == null ? '' : String(d.sortValue));
      this.color.set(d.color);
    }
  }

  protected cancel(): void { if (!this.saving()) { this.close.emit(); } }

  protected submit(): void {
    const text = this.text().trim();
    if (!text || this.saving()) { return; }
    const sortValue = parseInt(this.sortValue(), 10);
    this.save.emit({ text, sortValue: Number.isNaN(sortValue) ? null : sortValue, color: this.color() });
  }
}
