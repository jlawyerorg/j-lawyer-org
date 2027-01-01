import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_ROOT } from '../core/api';
import { OfficePreview } from '../shared/document-preview.models';

/** `documents` = Dokumentvorlagen (with folders), `letterheads` = Briefköpfe (flat). */
export type TemplateKind = 'documents' | 'letterheads';

/**
 * Administration of document templates and letterheads (/v8/template-files/{kind}). Folders are
 * paths from the template root: "/" = top level, "/Briefe/Mahnungen" = sub folder.
 */
@Injectable({ providedIn: 'root' })
export class TemplateFilesService {
  private readonly http = inject(HttpClient);

  folders(kind: TemplateKind): Observable<string[]> {
    return this.http.get<string[]>(url(kind, 'folders')).pipe(map((rows) => rows ?? []));
  }

  addFolder(kind: TemplateKind, parent: string, name: string): Observable<unknown> {
    return this.http.post(url(kind, 'folders'), { folder: parent, name });
  }

  renameFolder(kind: TemplateKind, folder: string, newName: string): Observable<unknown> {
    return this.http.put(url(kind, 'folders'), { folder, newName });
  }

  /** Deletes the folder including everything in it. */
  deleteFolder(kind: TemplateKind, folder: string): Observable<unknown> {
    return this.http.delete(url(kind, 'folders'), { params: new HttpParams({ fromObject: { folder } }) });
  }

  files(kind: TemplateKind, folder: string): Observable<string[]> {
    return this.http.get<string[]>(url(kind, 'files'), { params: new HttpParams({ fromObject: { folder } }) })
      .pipe(map((rows) => rows ?? []));
  }

  /** Creates a template from the server's master template; `name` has to end with .odt or .ods. */
  createFromMaster(kind: TemplateKind, folder: string, name: string): Observable<unknown> {
    return this.http.post(url(kind, 'files'), { folder, name });
  }

  upload(kind: TemplateKind, folder: string, name: string, base64content: string): Observable<unknown> {
    return this.http.post(url(kind, 'files'), { folder, name, base64content });
  }

  copy(kind: TemplateKind, copyFromFolder: string, copyOf: string, folder: string, name: string): Observable<unknown> {
    return this.http.post(url(kind, 'files'), { folder, name, copyOf, copyFromFolder });
  }

  /** Renames a template and/or moves it to another folder. */
  move(kind: TemplateKind, folder: string, name: string, newFolder: string, newName: string): Observable<unknown> {
    return this.http.put(url(kind, 'files'), { folder, name, newFolder, newName });
  }

  deleteFile(kind: TemplateKind, folder: string, name: string): Observable<unknown> {
    return this.http.delete(url(kind, 'files'), { params: new HttpParams({ fromObject: { folder, name } }) });
  }

  content(kind: TemplateKind, folder: string, name: string): Observable<string> {
    return this.http.get<{ base64content: string }>(url(kind, 'content'), { params: new HttpParams({ fromObject: { folder, name } }) })
      .pipe(map((dto) => dto.base64content ?? ''));
  }

  replaceContent(kind: TemplateKind, folder: string, name: string, base64content: string): Observable<unknown> {
    return this.http.put(url(kind, 'content'), { folder, name, base64content });
  }

  /** A PDF if the server can convert the file (StirlingPDF), otherwise its text. */
  preview(kind: TemplateKind, folder: string, name: string): Observable<OfficePreview> {
    return this.http.get<OfficePreview>(url(kind, 'preview'), { params: new HttpParams({ fromObject: { folder, name } }) });
  }
}

function url(kind: TemplateKind, resource: string): string {
  return `${API_ROOT}/v8/template-files/${kind}/${resource}`;
}
