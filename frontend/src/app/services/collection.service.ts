
import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import {
  CollectionEntry,
  CollectionFilterOptions,
  CollectionQuery,
  CollectionRequest,
  CollectionUpdateRequest
} from '../models/collection.model';

@Injectable({ providedIn: 'root' })
export class CollectionService {
  private readonly apiUrl = `${environment.apiUrl}/collections`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  getMyCollection(query: CollectionQuery = {}): Observable<CollectionEntry[]> {
    return defer(() =>
      this.http.get<CollectionEntry[]>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders(),
        params: this.toParams(query)
      })
    );
  }

  getFilterOptions(): Observable<CollectionFilterOptions> {
    return defer(() =>
      this.http.get<CollectionFilterOptions>(`${this.apiUrl}/filters`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  addGame(request: CollectionRequest): Observable<CollectionEntry> {
    return this.http.post<CollectionEntry>(this.apiUrl, request, {
      headers: this.authService.getAuthorizationHeaders()
    });
  }

  updateGame(
    entryId: number,
    request: CollectionUpdateRequest
  ): Observable<CollectionEntry> {
    return defer(() =>
      this.http.put<CollectionEntry>(
        `${this.apiUrl}/${entryId}`,
        request,
        { headers: this.authService.getAuthorizationHeaders() }
      )
    );
  }

  /** hours = null goes back to the genre-based estimate. */
  setHoursToBeat(entryId: number, hours: number | null): Observable<CollectionEntry> {
    return defer(() =>
      this.http.put<CollectionEntry>(
        `${this.apiUrl}/${entryId}/hours-to-beat`,
        { hours },
        { headers: this.authService.getAuthorizationHeaders() }
      )
    );
  }

  removeGame(entryId: number): Observable<void> {
    return defer(() =>
      this.http.delete<void>(`${this.apiUrl}/${entryId}`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  private toParams(query: CollectionQuery): HttpParams {
    let params = new HttpParams();

    for (const [key, value] of Object.entries(query)) {
      const trimmed = typeof value === 'string' ? value.trim() : value;

      if (trimmed) {
        params = params.set(key, trimmed);
      }
    }

    return params;
  }
}
