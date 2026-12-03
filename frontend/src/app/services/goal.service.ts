import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import { Goal, GoalRequest } from '../models/goal.model';

@Injectable({ providedIn: 'root' })
export class GoalService {
  private readonly apiUrl = `${environment.apiUrl}/goals`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  getGoals(): Observable<Goal[]> {
    return defer(() =>
      this.http.get<Goal[]>(this.apiUrl, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  createGoal(request: GoalRequest): Observable<Goal> {
    return defer(() =>
      this.http.post<Goal>(this.apiUrl, request, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }

  deleteGoal(id: number): Observable<void> {
    return defer(() =>
      this.http.delete<void>(`${this.apiUrl}/${id}`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }
}
