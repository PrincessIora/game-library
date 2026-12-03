import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, defer } from 'rxjs';

import { AuthService } from './auth.service';
import { DashboardStats } from '../models/dashboard-stats.model';

@Injectable({ providedIn: 'root' })
export class StatsService {
  private readonly apiUrl = `${environment.apiUrl}/stats`;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) {}

  // defer() so a missing login surfaces as an observable error
  // instead of a synchronous throw from getAuthorizationHeaders().
  getDashboard(): Observable<DashboardStats> {
    return defer(() =>
      this.http.get<DashboardStats>(`${this.apiUrl}/dashboard`, {
        headers: this.authService.getAuthorizationHeaders()
      })
    );
  }
}
