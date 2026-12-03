import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import {
  SteamAccount,
  SteamAchievementImport,
  SteamGameStats,
  SteamSyncResult,
  SteamSyncStatus
} from '../models/steam-account.model';

@Injectable({ providedIn: 'root' })
export class SteamAccountService {
  private readonly apiUrl = `${environment.apiUrl}/steam-account`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // null when no Steam account is linked (backend answers 204).
  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  getAccount(): Observable<SteamAccount | null> {
    return defer(() =>
      this.http.get<SteamAccount | null>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  link(profile: string): Observable<SteamAccount> {
    return defer(() =>
      this.http.put<SteamAccount>(this.apiUrl, { profile }, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  unlink(): Observable<void> {
    return defer(() =>
      this.http.delete<void>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  sync(): Observable<SteamSyncResult> {
    return defer(() =>
      this.http.post<SteamSyncResult>(`${this.apiUrl}/sync`, null, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  importAchievements(appId: number): Observable<SteamAchievementImport> {
    return defer(() =>
      this.http.post<SteamAchievementImport>(`${this.apiUrl}/games/${appId}/achievements/import`, null, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  getGameStats(appId: number): Observable<SteamGameStats> {
    return defer(() =>
      this.http.get<SteamGameStats>(`${this.apiUrl}/games/${appId}/stats`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  status(): Observable<SteamSyncStatus> {
    return defer(() =>
      this.http.get<SteamSyncStatus>(`${this.apiUrl}/sync/status`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }
}
