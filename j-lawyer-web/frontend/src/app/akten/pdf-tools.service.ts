import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { API_ROOT } from '../core/api';
import { PdfTool } from './document-actions.util';

const PDF_V8 = `${API_ROOT}/v8/pdf`;

/** Result of a tool; `id` is null if the document was left unchanged. */
export interface PdfResult { id: string | null; name: string; size: number; oldSize?: number; }
/** A result that is only shown, not stored; no content if there is nothing to show. */
export interface PdfPreview extends Partial<PdfRedaction> { base64content?: string; size?: number; oldSize?: number; skipped?: Record<string, string>; }
/** `skipped`: names of unreadable documents that were left out, with the reason. */
export interface PdfMerge extends PdfResult { skipped?: Record<string, string>; }
export interface PdfStamp { text: string; fontSize: number; color: string; position: string; rotation: number; }
export interface PdfRedaction {
  hits: number; notFound: string[]; remaining: string[]; pagesWithoutText: number[];
  /** Null if nothing was stored. */
  document: PdfResult | null;
}

/** The server-side PDF tools for case documents (/v8/pdf). An empty file name replaces the document's content. */
@Injectable({ providedIn: 'root' })
export class PdfToolsService {
  private readonly http = inject(HttpClient);

  /** Page count and a range of pages as Base64 JPEG images; `count` 0 for the page count only. */
  pages(id: string, from: number, count: number, width = 160): Observable<{ pageCount: number; images: string[] }> {
    return this.http.get<{ pageCount: number; images: string[] }>(`${this.doc(id)}/pages`, { params: { from, count, width } });
  }

  merge(data: { documentIds: string[]; fileName: string; tableOfContents: boolean; pageNumbers: boolean }): Observable<PdfMerge> {
    return this.http.post<PdfMerge>(`${PDF_V8}/merge`, data);
  }

  split(id: string, splitAfter: number[], fileName: string): Observable<PdfResult[]> {
    return this.http.post<PdfResult[]>(`${this.doc(id)}/split`, { splitAfter, fileName });
  }

  /** @param pages page numbers starting at 1, every page once */
  reorder(id: string, pages: number[], fileName: string): Observable<PdfResult> {
    return this.http.post<PdfResult>(`${this.doc(id)}/reorder`, { pages, fileName });
  }

  stamps(): Observable<PdfStamp[]> {
    return this.http.get<PdfStamp[]>(`${PDF_V8}/stamps`);
  }

  stamp(id: string, stamp: PdfStamp, fileName: string): Observable<PdfResult> {
    return this.http.post<PdfResult>(`${this.doc(id)}/stamp`, { ...stamp, fileName });
  }

  redactionTerms(id: string): Observable<string[]> {
    return this.http.get<string[]>(`${this.doc(id)}/redaction-terms`);
  }

  redact(id: string, terms: string[], fileName: string): Observable<PdfRedaction> {
    return this.http.post<PdfRedaction>(`${this.doc(id)}/redact`, { terms, fileName });
  }

  shrink(id: string, data: { quality: number; scale: number; colorMode: string; fileName: string }): Observable<PdfResult> {
    return this.http.post<PdfResult>(`${this.doc(id)}/shrink`, data);
  }

  /** Runs a tool without storing the result. @param id the document, empty for merging */
  preview(tool: PdfTool, id: string, data: object): Observable<PdfPreview> {
    return this.http.post<PdfPreview>(`${tool === 'merge' ? PDF_V8 : this.doc(id)}/${tool}`, data, { params: { preview: true } });
  }

  /** The password agreed with a contact for encrypted documents; empty if there is none. */
  contactPassword(addressId: string): Observable<string> {
    return this.http.get<{ encryptionPwd?: string }>(`${API_ROOT}/v2/contacts/${encodeURIComponent(addressId)}`).pipe(map((c) => c.encryptionPwd?.trim() ?? ''));
  }

  encrypt(id: string, password: string): Observable<{ fileName: string; base64content: string }> {
    return this.http.post<{ fileName: string; base64content: string }>(`${this.doc(id)}/encrypt`, { password });
  }

  private doc(id: string): string {
    return `${PDF_V8}/documents/${encodeURIComponent(id)}`;
  }
}
