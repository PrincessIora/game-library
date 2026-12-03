import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import {
  AchievementComparison,
  FriendComparison,
  FriendList,
  FriendRequests,
  FriendSyncResult,
  SiteFriend,
  UserSearchResult
} from '../models/friend.model';

@Injectable({ providedIn: 'root' })
export class FriendService {
  private readonly apiUrl = `${environment.apiUrl}/friends`;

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

  searchUsers(query: string): Observable<UserSearchResult[]> {
    return defer(() =>
      this.http.get<UserSearchResult[]>(`${this.apiUrl}/users/search`, {
        headers: this.authService.getAuthorizationHeaders(),
        params: new HttpParams().set('q', query)
      })
    );
  }

  requests(): Observable<FriendRequests> {
    return defer(() =>
      this.http.get<FriendRequests>(`${this.apiUrl}/requests`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  // Accepts their request instead if they already sent one.
  sendRequest(userId: number): Observable<UserSearchResult> {
    return defer(() =>
      this.http.post<UserSearchResult>(`${this.apiUrl}/requests/user/${userId}`, null, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  acceptRequest(requestId: number): Observable<SiteFriend> {
    return defer(() =>
      this.http.post<SiteFriend>(`${this.apiUrl}/requests/${requestId}/accept`, null, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  // Declines a received request or cancels a sent one.
  deleteRequest(requestId: number): Observable<void> {
    return defer(() =>
      this.http.delete<void>(`${this.apiUrl}/requests/${requestId}`, {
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
