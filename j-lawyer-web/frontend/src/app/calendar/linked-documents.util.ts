import { LinkedDocument } from './calendar.models';

/** Max. number of document names listed in a paperclip tooltip before "… and n more". */
export const LINKED_DOCS_TOOLTIP_MAX = 10;

/**
 * Wire shape of a document linked to a calendar entry, as returned by
 * GET /v8/calendar/events (field `documents`), GET /v8/calendar/events/{id}/documents and
 * GET /v8/cases/{id}/calendar-document-links (values of the event-id map).
 */
export interface LinkedDocumentDto {
  id: string;
  name: string;
  folderId?: string | null;
  folderName?: string | null;
  linkedBy?: string | null;
  linkedDate?: number | null;
}

/** Maps the (optional) wire array to the read-only client model; [] when absent. */
export function toLinkedDocuments(rows: LinkedDocumentDto[] | null | undefined): LinkedDocument[] {
  return (rows ?? []).map((d) => ({ id: d.id, name: d.name ?? '', folderName: d.folderName ?? null }));
}

/**
 * Tooltip text for the paperclip indicator: the first {@link LINKED_DOCS_TOOLTIP_MAX} document
 * names, one per line, followed by the (already translated) "… and n more" label when there are
 * more. Callers pass the label via the transloco pipe with `n = docs.length - LINKED_DOCS_TOOLTIP_MAX`
 * so it follows the active language.
 */
export function linkedDocsTooltip(docs: LinkedDocument[], moreLabel: string): string {
  const names = docs.slice(0, LINKED_DOCS_TOOLTIP_MAX).map((d) => d.name);
  if (docs.length > LINKED_DOCS_TOOLTIP_MAX) {
    names.push(moreLabel);
  }
  return names.join('\n');
}
