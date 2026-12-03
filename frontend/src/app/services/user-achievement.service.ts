import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import {
  UserAchievementProgress,
  UserAchievementRequest
} from '../models/user-achievement.model';

@Injectable({ providedIn: 'root' })
export class UserAchievementService {
  private readonly apiUrl = `${environment.apiUrl}/userAchievements`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  getMyProgress(appId: number): Observable<UserAchievementProgress[]> {
    return defer(() =>
      this.http.get<UserAchievementProgress[]>(`${this.apiUrl}/games/${appId}`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  setCompleted(appId: number, request: UserAchievementRequest): Observable<UserAchievementProgress> {
    return defer(() =>
      this.http.put<UserAchievementProgress>(`${this.apiUrl}/games/${appId}`, request, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }
}
