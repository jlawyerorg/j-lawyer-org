import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { TAG_COLORS } from '../shared/tag-definition.models';

/** Chooses the color of a tag or of a value of a list tag from the fixed palette, or none. */
@Component({
  selector: 'jl-tag-color-picker',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <span class="lbl">{{ 'settings.tags.color' | transloco }}</span>
    <span class="row">
      @for (c of colors; track c) {
        <button type="button" class="sw" [style.background]="c" [class.active]="color() === c" (click)="colorChange.emit(c)"
                [attr.aria-label]="('settings.tags.color' | transloco) + ' ' + c" [attr.aria-pressed]="color() === c"></button>
      }
      <button type="button" class="sw none" [class.active]="!color()" (click)="colorChange.emit(null)"
              [attr.aria-label]="'settings.tags.noColor' | transloco" [attr.aria-pressed]="!color()"
              [title]="'settings.tags.noColor' | transloco">
        <jl-icon name="close" [size]="12" />
      </button>
    </span>
  `,
  styles: [`
    :host { display: flex; flex-direction: column; gap: 5px; }
    .lbl { font-size: .8rem; color: var(--jl-ink-faint); }
    .row { display: grid; grid-template-columns: repeat(8, 24px); gap: 7px; }
    .sw { width: 24px; height: 24px; border-radius: 6px; border: 1px solid var(--jl-line-strong); cursor: pointer; display: inline-grid;
      place-items: center; color: var(--jl-ink-soft); padding: 0; }
    .sw.none { background: var(--jl-surface); }
    .sw.active { outline: 2px solid var(--jl-blue); outline-offset: 1px; }
  `],
})
export class TagColorPickerComponent {
  /** The chosen color as `#rrggbb`, null for none. */
  readonly color = input<string | null>(null);
  readonly colorChange = output<string | null>();

  protected readonly colors = TAG_COLORS;
}
