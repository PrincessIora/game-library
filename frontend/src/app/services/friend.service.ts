import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import {
  AchievementComparison,
  FriendComparison,
  FriendList,
  FriendSyncResult
} from '../models/friend.model';

@Injectable({ providedIn: 'root' })
export class FriendService {
  private readonly apiUrl = 'http://localhost:8080/friends';

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  list(): Observable<FriendList> {
    return defer(() =>
      this.http.get<FriendList>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  sync(): Observable<FriendSyncResult> {
    return defer(() =>
      this.http.post<FriendSyncResult>(`${this.apiUrl}/sync`, null, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  compare(steamId: string): Observable<FriendComparison> {
    return defer(() =>
      this.http.get<FriendComparison>(`${this.apiUrl}/${encodeURIComponent(steamId)}/compare`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  compareAchievements(steamId: string, appId: number): Observable<AchievementComparison> {
    return defer(() =>
      this.http.get<AchievementComparison>(
        `${this.apiUrl}/${encodeURIComponent(steamId)}/games/${appId}/achievements`,
        { headers: this.authService.getAuthorizationHeaders() }
      )
    );
  }
}
