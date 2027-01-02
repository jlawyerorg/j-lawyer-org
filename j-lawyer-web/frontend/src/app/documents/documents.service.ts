import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_ROOT } from '../core/api';
import { SearchHit } from './search.models';

const SEARCH_BASE = `${API_ROOT}/v8/search`;
const CASE_SEARCH = `${API_ROOT}/v8/profile/case-search`;

/** Wire shape returned by the fulltext endpoint (only the fields we consume). */
interface SearchHitDto {
  id: string;
  fileName: string;
  archiveFileId: string;
  archiveFileName: string;
  archiveFileNumber: string;
  snippet: string;
  score: number;
  relevanceRanked?: boolean;
}

/**
 * Global document search against the real REST API (GET /v8/search/fulltext, Lucene-backed,
 * ACL-restricted server-side). The Bearer token is attached by authInterceptor.
 */
@Injectable({ providedIn: 'root' })
export class DocumentsService {
  private readonly http = inject(HttpClient);

  /** Runs a search over the document index, optionally within one case; returns the ranked hits. */
  searchFulltext(query: string, maxDocs = 50, caseId?: string): Observable<SearchHit[]> {
    let params = new HttpParams().set('query', query).set('maxDocs', String(maxDocs));
    if (caseId) { params = params.set('caseId', caseId); }
    return this.http.get<SearchHitDto[]>(`${SEARCH_BASE}/fulltext`, { params }).pipe(
      map((rows) => {
        const best = rows?.[0]?.score ?? 0;
        return (rows ?? []).map((r) => toHit(r, best));
      }),
    );
  }

  /** Whether the search within a case covers the contents (setting shared with the desktop client). */
  caseFulltext(): Observable<boolean> {
    return this.http.get<{ fulltext: boolean }>(CASE_SEARCH).pipe(map((s) => s.fulltext === true));
  }

  saveCaseFulltext(fulltext: boolean): Observable<unknown> {
    return this.http.put(CASE_SEARCH, { fulltext });
  }
}

function toHit(dto: SearchHitDto, best: number): SearchHit {
  return {
    id: dto.id,
    fileName: dto.fileName ?? '',
    archiveFileId: dto.archiveFileId ?? '',
    archiveFileName: dto.archiveFileName ?? '',
    archiveFileNumber: dto.archiveFileNumber ?? '',
    snippet: dto.snippet ?? '',
    relevance: dto.relevanceRanked !== false && best > 0 ? dto.score / best : null,
    ext: extensionOf(dto.fileName ?? ''),
  };
}

function extensionOf(name: string): string {
  const dot = name.lastIndexOf('.');
  return dot > -1 && dot < name.length - 1 ? name.slice(dot + 1).toUpperCase() : '';
}
