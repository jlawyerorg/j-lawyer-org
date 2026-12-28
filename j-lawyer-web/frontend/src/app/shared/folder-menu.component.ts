import { ChangeDetectionStrategy, Component, ElementRef, inject, input, output, signal, viewChild } from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { IconComponent } from './icon.component';

/**
 * "⋯" context menu for a folder row in a mailbox/postbox folder tree (E-Mail and beA modules).
 * Offers "new sub folder …" (asks for the name in a small dialog), optionally "hide", and
 * "delete folder …" (asks for confirmation). The menu itself does no I/O — the host performs the
 * REST call on the emitted event and refreshes its tree. The trigger button appears on row hover
 * (`.fld-row:hover`) and is always visible on touch devices; the menu is fixed-positioned so it is
 * not clipped by the scrolling folder column. Right-click on the host row can open it via
 * {@link openAt}.
 */
@Component({
  selector: 'jl-folder-menu',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <button #trigger type="button" class="fm-btn" [class.open]="menuPos()" [disabled]="busy()"
            (click)="toggle($event)" [title]="'folderMenu.actions' | transloco"
            [attr.aria-label]="'folderMenu.actions' | transloco" aria-haspopup="menu" [attr.aria-expanded]="!!menuPos()">
      <jl-icon name="more" [size]="14" />
    </button>

    @if (menuPos(); as p) {
      <div class="fm-backdrop" (click)="close()" (contextmenu)="$event.preventDefault(); close()"></div>
      <div class="fm-menu" role="menu" [style.top.px]="p.top" [style.left.px]="p.left" (keydown.escape)="close()">
        @if (canCreate()) {
          <button type="button" role="menuitem" class="fm-item" (click)="startCreate()">
            <jl-icon name="plus" [size]="14" /><span>{{ 'folderMenu.newSubfolder' | transloco }}</span>
          </button>
        }
        @if (canHide()) {
          <button type="button" role="menuitem" class="fm-item" (click)="emitHide()">
            <jl-icon name="eye-off" [size]="14" /><span>{{ 'folderMenu.hide' | transloco }}</span>
          </button>
        }
        @if (canDelete()) {
          <button type="button" role="menuitem" class="fm-item danger" (click)="confirmDelete()">
            <jl-icon name="trash" [size]="14" /><span>{{ 'folderMenu.delete' | transloco }}</span>
          </button>
        }
        @if (!canCreate() && !canHide() && !canDelete()) {
          <span class="fm-empty">{{ 'folderMenu.noActions' | transloco }}</span>
        }
      </div>
    }

    @if (naming()) {
      <div class="fm-dlg-backdrop" (click)="naming.set(false)"></div>
      <form class="fm-dlg" role="dialog" aria-modal="true" (submit)="$event.preventDefault(); submitName()"
            (keydown.escape)="naming.set(false)">
        <h2>{{ 'folderMenu.newTitle' | transloco }}</h2>
        <p class="fm-parent">{{ 'folderMenu.newIn' | transloco: { name: folderName() } }}</p>
        <input #nameInput type="text" [value]="newName()" (input)="newName.set($any($event.target).value)"
               [placeholder]="'folderMenu.namePlaceholder' | transloco" autocomplete="off" maxlength="200" />
        <div class="fm-dlg-foot">
          <button type="button" class="fm-ghost" (click)="naming.set(false)">{{ 'folderMenu.cancel' | transloco }}</button>
          <button type="submit" class="fm-primary" [disabled]="!newName().trim()">{{ 'folderMenu.create' | transloco }}</button>
        </div>
      </form>
    }
  `,
  styles: `
    :host { flex: none; display: inline-flex; }
    .fm-btn {
      display: inline-grid; place-items: center; width: 26px; height: 26px; margin-right: 6px; border-radius: 6px;
      border: 0; background: transparent; color: var(--jl-ink-faint); cursor: pointer; opacity: 0;
    }
    :host-context(.fld-row:hover) .fm-btn, .fm-btn:focus-visible, .fm-btn.open { opacity: 1; }
    .fm-btn:hover, .fm-btn.open { background: var(--jl-surface-alt); color: var(--jl-blue); }
    .fm-btn:disabled { opacity: .4; cursor: default; }
    @media (hover: none) { .fm-btn { opacity: .75; width: 32px; height: 32px; } }

    .fm-backdrop { position: fixed; inset: 0; z-index: 70; }
    .fm-menu {
      position: fixed; z-index: 71; min-width: 200px; padding: 5px; display: flex; flex-direction: column;
      background: var(--jl-surface); border: 1px solid var(--jl-line-strong); border-radius: 9px;
      box-shadow: 0 8px 28px rgba(11, 27, 44, .22);
    }
    .fm-item {
      display: flex; align-items: center; gap: 9px; width: 100%; text-align: left; font: inherit; font-size: .84rem;
      padding: 8px 10px; border: 0; border-radius: 6px; background: transparent; color: var(--jl-ink); cursor: pointer;
      white-space: nowrap;
    }
    .fm-item:hover, .fm-item:focus-visible { background: var(--jl-surface-alt); }
    .fm-item.danger { color: var(--jl-red); }
    .fm-empty { padding: 8px 10px; font-size: .82rem; color: var(--jl-ink-faint); }

    .fm-dlg-backdrop { position: fixed; inset: 0; z-index: 72; background: rgba(6, 14, 22, .5); }
    .fm-dlg {
      position: fixed; z-index: 73; top: 50%; left: 50%; transform: translate(-50%, -50%);
      width: min(400px, 94vw); display: flex; flex-direction: column; gap: 10px; padding: 16px;
      background: var(--jl-surface); color: var(--jl-ink); border: 1px solid var(--jl-line); border-radius: 14px;
      box-shadow: 0 24px 60px rgba(0, 0, 0, .32);
    }
    .fm-dlg h2 { margin: 0; font-size: 1rem; font-weight: 800; }
    .fm-parent { margin: 0; font-size: .82rem; color: var(--jl-ink-soft); overflow-wrap: anywhere; }
    .fm-dlg input {
      font: inherit; font-size: .9rem; color: var(--jl-ink); padding: 8px 10px; outline: none;
      border: 1px solid var(--jl-line-strong); border-radius: 8px; background: var(--jl-surface);
    }
    .fm-dlg input:focus { border-color: var(--jl-blue); }
    .fm-dlg-foot { display: flex; justify-content: flex-end; gap: 8px; margin-top: 4px; }
    .fm-ghost, .fm-primary { font: inherit; font-size: .86rem; padding: 8px 14px; border-radius: 8px; cursor: pointer; }
    .fm-ghost { border: 1px solid var(--jl-line-strong); background: var(--jl-surface); color: var(--jl-ink); }
    .fm-ghost:hover { background: var(--jl-surface-alt); }
    .fm-primary { border: 0; background: var(--jl-blue); color: #fff; font-weight: 600; }
    .fm-primary:disabled { opacity: .55; cursor: default; }
  `,
})
export class FolderMenuComponent {
  private readonly transloco = inject(TranslocoService);

  /** Display name of the folder (used in the dialogs). */
  readonly folderName = input.required<string>();
  readonly canCreate = input(true);
  readonly canDelete = input(false);
  readonly canHide = input(false);
  /** Disables the trigger while the host performs an action on this folder. */
  readonly busy = input(false);

  /** A sub folder with the given (trimmed) name should be created below this folder. */
  readonly createSubfolder = output<string>();
  /** The user confirmed deleting this folder. */
  readonly deleteFolder = output<void>();
  /** The user chose to hide this folder (the host confirms/handles it). */
  readonly hideFolder = output<void>();

  protected readonly menuPos = signal<{ top: number; left: number } | null>(null);
  protected readonly naming = signal(false);
  protected readonly newName = signal('');

  private readonly trigger = viewChild<ElementRef<HTMLButtonElement>>('trigger');
  private readonly nameInput = viewChild<ElementRef<HTMLInputElement>>('nameInput');

  protected toggle(ev: MouseEvent): void {
    ev.stopPropagation();
    if (this.menuPos()) { this.close(); return; }
    const r = this.trigger()?.nativeElement.getBoundingClientRect();
    if (!r) { return; }
    this.openAt(r.right, r.bottom + 4, true);
  }

  /**
   * Opens the menu at viewport coordinates (e.g. from a right-click on the folder row).
   * `alignRight` anchors the menu's right edge at x (used for the trigger button).
   */
  openAt(x: number, y: number, alignRight = false): void {
    const width = 210;
    const height = 130;
    let left = alignRight ? x - width : x;
    left = Math.max(8, Math.min(left, window.innerWidth - width - 8));
    let top = y;
    if (top + height > window.innerHeight - 8) { top = Math.max(8, y - height - 34); }
    this.menuPos.set({ top, left });
  }

  protected close(): void {
    this.menuPos.set(null);
  }

  protected startCreate(): void {
    this.close();
    this.newName.set('');
    this.naming.set(true);
    // focus the name field once the dialog is rendered
    setTimeout(() => this.nameInput()?.nativeElement.focus());
  }

  protected submitName(): void {
    const name = this.newName().trim();
    if (!name) { return; }
    this.naming.set(false);
    this.createSubfolder.emit(name);
  }

  protected emitHide(): void {
    this.close();
    this.hideFolder.emit();
  }

  protected confirmDelete(): void {
    this.close();
    if (confirm(this.transloco.translate('folderMenu.confirmDelete', { name: this.folderName() }))) {
      this.deleteFolder.emit();
    }
  }
}
