import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_ROOT } from '../core/api';

const TEMPLATES_V6 = `${API_ROOT}/v6/templates/documents`;
const TEMPLATES_V8 = `${API_ROOT}/v8/templates/documents`;

/** A placeholder override sent when creating a document (RestfulPlaceholderV6). */
export interface TemplatePlaceholderValue {
  /** Placeholder key, with or without the surrounding curly braces (the server adds them). */
  placeHolderKey: string;
  placeHolderValue: string;
}

/** The document created from a template (RestfulDocumentV1, subset). */
export interface CreatedTemplateDocument {
  id: string;
  name: string;
  folderId?: string;
  caseId?: string;
}

/**
 * Document templates ("Dokumentvorlagen") over the v6 templates endpoint. Template folders are
 * addressed by their path from the template root ("/" = root, "/Briefe/Mahnungen" = sub folder);
 * the path is sent as ONE URL segment, so its slashes are percent-encoded.
 */
@Injectable({ providedIn: 'root' })
export class TemplatesService {
  private readonly http = inject(HttpClient);

  /** All template folder paths, sorted (GET /v6/templates/documents/folders). Contains "/" for the root. */
  folders(): Observable<string[]> {
    return this.http.get<string[]>(`${TEMPLATES_V6}/folders`).pipe(map((rows) => rows ?? []));
  }

  /** The template file names in a folder (GET /v6/templates/documents/{folder}). */
  templates(folder: string): Observable<string[]> {
    return this.http.get<string[]>(`${TEMPLATES_V6}/${seg(folder)}`).pipe(map((rows) => rows ?? []));
  }

  /**
   * The placeholder keys used by a template, resolved against a case so that case-form
   * placeholders are included (GET /v6/templates/documents/{folder}/{template}/{caseId}).
   * Script placeholders ("[[…]]") are filtered out server-side. Only keys are returned, no values.
   */
  placeholders(folder: string, template: string, caseId: string): Observable<string[]> {
    return this.http.get<string[]>(`${TEMPLATES_V6}/${seg(folder)}/${seg(template)}/${seg(caseId)}`)
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * The placeholders of a template WITH the values they resolve to for the case — the same values
   * {@link create} fills in without overrides (GET /v8/templates/documents/{folder}/{template}/{caseId}/values).
   * Keys carry the curly braces; non-text values (tables) come back empty.
   */
  placeholderValues(folder: string, template: string, caseId: string): Observable<TemplatePlaceholderValue[]> {
    return this.http.get<TemplatePlaceholderValue[]>(`${TEMPLATES_V8}/${seg(folder)}/${seg(template)}/${seg(caseId)}/values`)
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * Creates a case document from a template (PUT /v6/templates/documents/{folder}/{template}/{caseId}/{fileName}).
   * `fileName` is given WITHOUT extension (the server appends the template's). All placeholders are
   * filled from the case (all parties, case lawyer/assistant, case forms); `overrides` replace
   * individual values. The new document is stored in the root folder of the case.
   */
  create(folder: string, template: string, caseId: string, fileName: string,
         overrides: TemplatePlaceholderValue[]): Observable<CreatedTemplateDocument> {
    return this.http.put<CreatedTemplateDocument>(
      `${TEMPLATES_V6}/${seg(folder)}/${seg(template)}/${seg(caseId)}/${seg(fileName)}`, overrides);
  }
}

function seg(value: string): string {
  return encodeURIComponent(value);
}
