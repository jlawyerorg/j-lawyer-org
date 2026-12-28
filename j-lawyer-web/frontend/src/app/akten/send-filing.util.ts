import { Observable, forkJoin, of } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import { CasesService } from './cases.service';
import { DocFolder } from './case.models';
import { DocumentOrigin, originWriter } from './document-origin.util';

/** One entry of a flattened case folder tree for a `<select>` ('' = case root). */
export interface FilingFolderOption { id: string; name: string; depth: number; isRoot: boolean; }

/** Flattens a case folder tree (root first, children sorted by name) for a folder `<select>`. */
export function flattenCaseFolders(root: DocFolder | null, rootLabel: string): FilingFolderOption[] {
  const out: FilingFolderOption[] = [];
  const visit = (f: DocFolder, depth: number, isRoot: boolean): void => {
    out.push({ id: isRoot ? '' : f.id, name: isRoot ? (f.name || rootLabel) : f.name, depth, isRoot });
    [...(f.children ?? [])]
      .sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }))
      .forEach((c) => visit(c, depth + 1, false));
  };
  if (root) { visit(root, 0, true); } else { out.push({ id: '', name: rootLabel, depth: 0, isRoot: true }); }
  return out;
}

/** Replaces characters that are invalid in file names and caps the length. */
export function safeFileName(s: string): string {
  return (s ?? '').replace(/[\\/:*?"<>|]+/g, '_').trim().slice(0, 120);
}

/** Appends " (2)", " (3)", … before the extension until the name is not taken (case-insensitive). */
export function uniqueFileName(name: string, taken: Set<string>): string {
  if (!taken.has(name.toLowerCase())) { return name; }
  const dot = name.lastIndexOf('.');
  const stem = dot > 0 ? name.slice(0, dot) : name;
  const ext = dot > 0 ? name.slice(dot) : '';
  for (let i = 2; i < 1000; i++) {
    const candidate = `${stem} (${i})${ext}`;
    if (!taken.has(candidate.toLowerCase())) { return candidate; }
  }
  return `${stem} (${Date.now()})${ext}`;
}

/**
 * Files a just-sent message (.eml / .bea bytes) into a case, like the desktop "In Akte ablegen"
 * on sending: the name comes from the default document name template (subject + extension),
 * is made unique within the case, the document goes into `folderId` ('' = root) and gets the
 * message's origin metadata (title, date, correspondent). Emits the new document's id.
 */
export function fileSentMessage(cases: CasesService, caseId: string, folderId: string, subject: string,
                                fallbackName: string, ext: string, base64: string, origin: DocumentOrigin): Observable<string> {
  const base = (safeFileName(subject) || fallbackName) + ext;
  return forkJoin({
    name: cases.computeDocumentName(caseId, base, new Date(), ''),
    taken: cases.caseDocumentNames(caseId),
  }).pipe(
    map(({ name, taken }) => uniqueFileName(name, new Set(taken.map((n) => n.toLowerCase())))),
    switchMap((name) => cases.uploadDocument(caseId, name, base64, folderId || undefined)),
    switchMap((created) => originWriter(cases, caseId, origin)(created.id, { withTitle: true }).pipe(
      switchMap(() => of(created.id)),
    )),
  );
}
