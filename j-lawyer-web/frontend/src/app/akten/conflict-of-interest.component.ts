import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoModule } from '@jsverse/transloco';
import { IconComponent } from '../shared/icon.component';
import { ContactInvolvement } from '../contacts/contact.models';

/** The cases a contact is involved in under one role that differs from the requested one. */
export interface ConflictGroup {
  role: string;
  cases: { id: string; fileNumber: string; name: string }[];
}

/**
 * Conflict-of-interest check, ported from the desktop's ConflictOfInterestUtils.checkForConflicts:
 * collects the contact's involvements under a role other than `requestedType`, grouped by role.
 * It is a conflict when those span more than one case, or exactly one case that is not the target
 * case (the same person in different roles within one case is fine). Returns the groups to show,
 * or null when there is no conflict.
 */
export function findConflicts(
  involvements: ContactInvolvement[], requestedType: string, caseId: string,
): ConflictGroup[] | null {
  const groups = new Map<string, ConflictGroup>();
  const caseIds = new Set<string>();
  for (const inv of involvements) {
    if (inv.role === requestedType) {
      continue;
    }
    let g = groups.get(inv.role);
    if (!g) {
      g = { role: inv.role, cases: [] };
      groups.set(inv.role, g);
    }
    if (!g.cases.some((c) => c.id === inv.caseId)) {
      g.cases.push({ id: inv.caseId, fileNumber: inv.fileNumber, name: inv.name });
    }
    caseIds.add(inv.caseId);
  }
  const conflict = caseIds.size > 1 || (caseIds.size === 1 && !caseIds.has(caseId));
  return conflict ? [...groups.values()] : null;
}

/**
 * Inline warning panel listing the cases in which a contact already appears in a different role
 * (desktop: ConflictOfInterestDialog). Purely presentational — the hosting dialog offers
 * "zurück" / "trotzdem hinzufügen", so the warning never blocks.
 */
@Component({
  selector: 'jl-conflict-of-interest',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="coi" role="alert">
      <div class="coi-h">
        <jl-icon name="shield" [size]="16" />
        <b>{{ 'akten.conflict.title' | transloco }}</b>
      </div>
      <p>{{ 'akten.conflict.request' | transloco: { name: name(), role: role() } }}</p>
      <p>{{ 'akten.conflict.intro' | transloco }}</p>
      <div class="coi-list">
        @for (g of groups(); track g.role) {
          <div class="coi-grp">
            <span class="coi-role">{{ g.role || '—' }}</span>
            <ul>
              @for (c of g.cases; track c.id) {
                <li><b>{{ c.fileNumber }}</b> {{ c.name }}</li>
              }
            </ul>
          </div>
        }
      </div>
    </div>
  `,
  styles: [`
    .coi {
      display: flex; flex-direction: column; gap: 6px; padding: 12px 14px; border-radius: 10px;
      border: 1px solid color-mix(in srgb, var(--jl-warning) 55%, transparent);
      background: color-mix(in srgb, var(--jl-warning) 12%, transparent); color: var(--jl-ink); font-size: .86rem;
    }
    .coi-h { display: flex; align-items: center; gap: 8px; color: var(--jl-ink); }
    .coi p { margin: 0; }
    .coi-list { display: flex; flex-direction: column; gap: 8px; max-height: 240px; overflow-y: auto; margin-top: 2px; }
    .coi-role { font-size: .72rem; font-weight: 800; text-transform: uppercase; letter-spacing: .03em; color: var(--jl-ink-soft); }
    .coi ul { margin: 3px 0 0; padding-left: 18px; }
    .coi li { margin: 2px 0; overflow-wrap: anywhere; }
  `],
})
export class ConflictOfInterestComponent {
  /** Display name of the contact to be added. */
  readonly name = input('');
  /** The role it is meant to get in this case. */
  readonly role = input('');
  readonly groups = input<ConflictGroup[]>([]);
}
