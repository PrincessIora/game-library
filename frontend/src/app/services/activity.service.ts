import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import { ActivityFeed } from '../models/activity.model';

@Injectable({ providedIn: 'root' })
export class ActivityService {
  private readonly apiUrl = `${environment.apiUrl}/activity`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  /** Newest first. Pass the previous page's nextBeforeId to load older items. */
  getFeed(before: number | null = null, limit = 15): Observable<ActivityFeed> {
    let params = new HttpParams().set('limit', limit);
    if (before !== null) {
      params = params.set('before', before);
    }

    return defer(() =>
      this.http.get<ActivityFeed>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders(),
        params
      })
    );
  }
}
