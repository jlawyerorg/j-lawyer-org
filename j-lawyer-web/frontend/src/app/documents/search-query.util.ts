/**
 * The fields the document search offers, with the prefix the server understands (same as the
 * desktop client's DocumentSearchPanel). Only one field per search is supported.
 */
export const SEARCH_FIELDS = {
  content: '', filename: 'dateiname:', casename: 'akte:', casenumber: 'az:', title: 'bezeichnung:', keyword: 'schlagwort:', correspondent: 'von:',
} as const;
export type SearchField = keyof typeof SEARCH_FIELDS;

const EXPLICIT_PREFIX = /^(dateiname|akte|az|bezeichnung|schlagwort|von|text)\s*:/i;

/** The query sent to the server; a prefix typed by the user wins over the selected field. */
export function buildQuery(field: SearchField, text: string): string {
  const value = text.trim();
  return !value || EXPLICIT_PREFIX.test(value) ? value : SEARCH_FIELDS[field] + value;
}

/** One segment of a text; matches of the search are marked. */
export interface Segment {
  text: string;
  mark: boolean;
}

/** Splits a text into plain and marked segments (CSP-safe, no innerHTML). */
export function highlightSegments(text: string, query: string): Segment[] {
  const terms = query.trim().replace(EXPLICIT_PREFIX, '').toLowerCase().split(/[\s"*?]+/).filter((t) => t.length >= 2);
  if (!terms.length) { return [{ text, mark: false }]; }
  // longest first, so that a term does not hide a longer one starting with it
  const escaped = [...new Set(terms)].sort((a, b) => b.length - a.length).map((t) => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
  // splitting on a capturing group yields the matched terms as segments of their own
  return text.split(new RegExp(`(${escaped.join('|')})`, 'gi')).filter((s) => s.length > 0)
    .map((s) => ({ text: s, mark: terms.includes(s.toLowerCase()) }));
}
