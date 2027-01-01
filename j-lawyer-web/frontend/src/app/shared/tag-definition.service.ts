import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of, shareReplay, tap } from 'rxjs';
import { API_ROOT } from '../core/api';
import { ConfiguredTags, TagDefinition, TagEntityType, TagValue } from './tag-definition.models';

const TAGS_V8 = `${API_ROOT}/v8/configuration/tags`;

/**
 * The editable attributes of a tag. When changing a tag, a missing name keeps the current one, so that a rename made
 * in the meantime is not undone.
 */
export interface TagWrite {
  name: string | null;
  color: string | null;
}

/** Towards the beginning or the end of the list. */
export type TagMove = 'up' | 'down';

/** The editable attributes of a value of a list tag. */
export interface TagValueWrite {
  /** When changing a value, null keeps the current text. */
  value: string | null;
  color: string | null;
}

/**
 * Tag definitions ("Etiketten") of cases, contacts and documents (/v8/configuration/tags). Reading is
 * open to any authenticated user; adds and changes need `createOptionGroupRole`, removals
 * `deleteOptionGroupRole`. With `updateAssigned`, renaming and removing also change the tags already
 * assigned, which needs `adminRole`. All of this is enforced by the server.
 */
@Injectable({ providedIn: 'root' })
export class TagDefinitionService {
  private readonly http = inject(HttpClient);
  private readonly cache = new Map<TagEntityType, Observable<ConfiguredTags>>();

  /** The definitions for showing and choosing tags. Cached until a definition is changed; empty on error. */
  configured(entityType: TagEntityType): Observable<ConfiguredTags> {
    let tags$ = this.cache.get(entityType);
    if (!tags$) {
      tags$ = this.list(entityType).pipe(
        map((rows) => new ConfiguredTags(rows)),
        catchError(() => {
          this.cache.delete(entityType);
          return of(new ConfiguredTags([]));
        }),
        shareReplay(1),
      );
      this.cache.set(entityType, tags$);
    }
    return tags$;
  }

  /** The definitions in display order, uncached. */
  list(entityType: TagEntityType): Observable<TagDefinition[]> {
    return this.http.get<TagDefinition[]>(`${TAGS_V8}/${entityType}`).pipe(map((rows) => rows ?? []));
  }

  create(entityType: TagEntityType, listTag: boolean, tag: TagWrite): Observable<TagDefinition> {
    return this.changed(entityType, this.http.post<TagDefinition>(`${TAGS_V8}/${entityType}`, { ...tag, listTag }));
  }

  update(entityType: TagEntityType, id: string, tag: TagWrite, updateAssigned: boolean): Observable<TagDefinition> {
    return this.changed(entityType,
      this.http.put<TagDefinition>(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}`, tag, { params: { updateAssigned } }));
  }

  /** Moves a tag one position among the tags of its kind and returns all definitions in the new order. */
  move(entityType: TagEntityType, id: string, direction: TagMove): Observable<TagDefinition[]> {
    return this.changed(entityType,
      this.http.post<TagDefinition[]>(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}/move`, null, { params: { direction } }))
      .pipe(map((rows) => rows ?? []));
  }

  remove(entityType: TagEntityType, id: string, updateAssigned: boolean): Observable<unknown> {
    return this.changed(entityType,
      this.http.delete(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}`, { params: { updateAssigned } }));
  }

  addValue(entityType: TagEntityType, id: string, value: TagValueWrite): Observable<TagValue> {
    return this.changed(entityType,
      this.http.post<TagValue>(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}/values`, value));
  }

  updateValue(entityType: TagEntityType, id: string, valueId: string, value: TagValueWrite, updateAssigned: boolean): Observable<TagValue> {
    return this.changed(entityType,
      this.http.put<TagValue>(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}/values/${encodeURIComponent(valueId)}`, value, { params: { updateAssigned } }));
  }

  removeValue(entityType: TagEntityType, id: string, valueId: string, updateAssigned: boolean): Observable<unknown> {
    return this.changed(entityType,
      this.http.delete(`${TAGS_V8}/${entityType}/${encodeURIComponent(id)}/values/${encodeURIComponent(valueId)}`, { params: { updateAssigned } }));
  }

  private changed<T>(entityType: TagEntityType, request: Observable<T>): Observable<T> {
    return request.pipe(tap(() => this.cache.delete(entityType)));
  }
}
