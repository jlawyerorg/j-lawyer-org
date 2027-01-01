import { HIGHLIGHTS } from '../akten/document-actions.util';

/** What a tag is attached to, as named by the REST API. */
export type TagEntityType = 'case' | 'address' | 'document';

/** A selectable value of a list tag (RestfulTagValueV8). */
export interface TagValue {
  id: string;
  value: string;
  /** `#rrggbb`, missing without a color. */
  color?: string | null;
}

/** A tag ("Etikett") or list tag ("Listenetikett") that can be assigned (RestfulTagDefinitionV8). */
export interface TagDefinition {
  id: string;
  name: string;
  listTag: boolean;
  sortValue: number;
  /** `#rrggbb`, missing without a color. Only simple tags have one, list tags are colored by their value. */
  color?: string | null;
  values: TagValue[];
}

/** Inline style of a colored tag; null leaves the default look. */
export type TagStyle = Record<string, string> | null;

/** The colors to choose from, same as `DefaultColorTheme.getTagColors()` in the desktop client. */
export const TAG_COLORS: string[] = HIGHLIGHTS.map((h) => h.hex).filter((hex) => hex !== '#ffffff');

/** The configured tags of one entity type, for showing them in order and color. */
export class ConfiguredTags {
  /** List tags in display order. */
  readonly listTags: TagDefinition[];
  /** Names of the simple tags in display order. */
  readonly simpleNames: string[];

  private readonly positions = new Map<string, number>();
  private readonly styles = new Map<string, TagStyle>();

  /** @param definitions the definitions in display order, as the server returns them */
  constructor(definitions: TagDefinition[]) {
    this.listTags = definitions.filter((d) => d.listTag);
    this.simpleNames = definitions.filter((d) => !d.listTag).map((d) => d.name);
    definitions.forEach((d, i) => {
      this.positions.set(d.name, i);
      if (d.listTag) {
        d.values.forEach((v) => this.styles.set(styleKey(d.name, v.value), tagStyle(v.color)));
      } else {
        this.styles.set(styleKey(d.name), tagStyle(d.color));
      }
    });
  }

  /** Whether any tag is configured. */
  get any(): boolean { return this.positions.size > 0; }

  isListTag(name: string): boolean {
    return this.listTags.some((d) => d.name === name);
  }

  /** The style of a tag; for a list tag that of the given value. */
  style(name: string, value = ''): TagStyle {
    return this.styles.get(styleKey(name, value)) ?? null;
  }

  /** Sorts assigned tags into display order; tags without a definition come last, by name. */
  sorted<T extends { name: string }>(assigned: T[]): T[] {
    const end = this.positions.size;
    return [...assigned].sort((a, b) =>
      (this.positions.get(a.name) ?? end) - (this.positions.get(b.name) ?? end) || a.name.localeCompare(b.name));
  }
}

function styleKey(name: string, value = ''): string {
  return JSON.stringify([name, value]);
}

/** Opaque color with black or white text, whichever has the better contrast (at least 4.5:1). */
function tagStyle(color?: string | null): TagStyle {
  if (!color) { return null; }
  const luminance = relativeLuminance(color);
  const text = (luminance + 0.05) / 0.05 >= 1.05 / (luminance + 0.05) ? '#000000' : '#ffffff';
  return { background: color, color: text };
}

/** Relative luminance according to WCAG 2. */
function relativeLuminance(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}
