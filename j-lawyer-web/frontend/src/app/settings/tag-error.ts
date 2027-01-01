import { HttpErrorResponse } from '@angular/common/http';

/** The server's message for a rejected tag change, or '' if it sent none. */
export function tagErrorMessage(e: HttpErrorResponse): string {
  const body = e?.error;
  const raw = typeof body === 'string' ? body : (typeof body?.message === 'string' ? body.message : '');
  return raw.replace(/^\w*(?:Exception|Error):\s*/, '').trim();
}
