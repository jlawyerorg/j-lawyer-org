import { HttpClient, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, from, map, Observable, switchMap, throwError } from 'rxjs';
import { API_ROOT } from '../core/api';

export interface SyncedCase { id: string; fileNumber?: string; name?: string; }

/** Downloads of whole cases and several documents (/v8/exports). The browser saves the files. */
@Injectable({ providedIn: 'root' })
export class ExportService {
  private readonly http = inject(HttpClient);

  /** Saves cases with data and documents as HTML pages in a ZIP archive. */
  cases(caseIds: string[]): Observable<void> {
    return this.download('cases', { caseIds }).pipe(map(() => undefined));
  }

  /**
   * Saves several documents as a ZIP archive, a single one as it is.
   * @returns the number of documents that could not be converted to PDF and keep their format
   */
  documents(documentIds: string[], pdf: boolean): Observable<number> {
    return this.download('documents', { documentIds, pdf }).pipe(map((r) => Number(r.headers.get('X-Not-Converted') ?? 0)));
  }

  /** The cases the user has enabled for the app. */
  syncedCases(user: string): Observable<SyncedCase[]> {
    return this.http.get<SyncedCase[]>(`${API_ROOT}/v5/cases/list/synced/${encodeURIComponent(user)}`);
  }

  private download(kind: string, body: object): Observable<HttpResponse<Blob>> {
    return this.http.post(`${API_ROOT}/v8/exports/${kind}`, body, { observe: 'response', responseType: 'blob' }).pipe(
      map((r) => {
        const name = /filename\*=UTF-8''([^;]+)/.exec(r.headers.get('Content-Disposition') ?? '')?.[1];
        const url = URL.createObjectURL(r.body ?? new Blob());
        const a = document.createElement('a');
        a.href = url;
        a.download = name ? decodeURIComponent(name) : 'Export.zip';
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 10_000);
        return r;
      }),
      // the error is JSON, but arrives as a blob like the file
      catchError((e: HttpErrorResponse) => (e.error instanceof Blob ? from(e.error.text()) : from([''])).pipe(
        switchMap((text) => throwError(() => new Error(message(text)))),
      )),
    );
  }
}

function message(text: string): string {
  try {
    return (JSON.parse(text) as { message?: string }).message ?? '';
  } catch {
    return '';
  }
}
