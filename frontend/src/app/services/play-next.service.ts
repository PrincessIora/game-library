import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import { PlayNextQuery, PlayNextResponse } from '../models/play-next.model';

@Injectable({ providedIn: 'root' })
export class PlayNextService {
  private readonly apiUrl = `${environment.apiUrl}/play-next`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  suggest(query: PlayNextQuery = {}): Observable<PlayNextResponse> {
    let params = new HttpParams()
      .set('includeStarted', query.includeStarted ?? true)
      .set('includeWishlist', query.includeWishlist ?? false);

    if (query.maxHours) params = params.set('maxHours', query.maxHours);
    if (query.genre) params = params.set('genre', query.genre);
    for (const id of query.exclude ?? []) {
      params = params.append('exclude', id);
    }

    return defer(() =>
      this.http.get<PlayNextResponse>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders(),
        params
      })
    );
  }
}
