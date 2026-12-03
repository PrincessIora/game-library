import { environment } from '../../environments/environment';
import { Injectable, signal } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, catchError, finalize, map, of, tap } from 'rxjs';

import { UserResponse, AuthRequest } from '../models/user.model';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly apiUrl = `${environment.apiUrl}/auth`;
  private readonly storageKey = 'game-library-credentials';

  currentUser = signal<UserResponse | null>(null);
  isAuthenticated = signal(false);
  authLoading = signal(false);

  constructor(private http: HttpClient) {}

  private createHeaders(credentials: string): HttpHeaders {
    return new HttpHeaders({
      Authorization: `Basic ${credentials}`,
    });
  }

  private saveCredentials(username: string, password: string): string {
    const credentials = btoa(`${username}:${password}`);
    sessionStorage.setItem(this.storageKey, credentials);
    return credentials;
  }

  private getCredentials(): string | null {
    return sessionStorage.getItem(this.storageKey);
  }

  login(request: AuthRequest): Observable<UserResponse> {
    const credentials = btoa(`${request.username}:${request.password}`);

    return this.http
      .get<UserResponse>(`${this.apiUrl}/me`, {
        headers: this.createHeaders(credentials),
      })
      .pipe(
        tap((user) => {
          sessionStorage.setItem(this.storageKey, credentials);
          this.currentUser.set(user);
          this.isAuthenticated.set(true);
        }),
      );
  }

  register(request: AuthRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(`${this.apiUrl}/register`, request);
  }

  checkSession(): Observable<UserResponse | null> {
    const credentials = this.getCredentials();

    if (!credentials) {
      this.currentUser.set(null);
      this.isAuthenticated.set(false);
      return of(null);
    }

    return this.http
      .get<UserResponse>(`${this.apiUrl}/me`, {
        headers: this.createHeaders(credentials),
      })
      .pipe(
        tap((user) => {
          this.currentUser.set(user);
          this.isAuthenticated.set(true);
        }),
        map((user) => user),
        catchError(() => {
          this.clearAuthentication();
          return of(null);
        }),
      );
  }

  logout(): Observable<void> {
    const credentials = this.getCredentials();

    if (!credentials) {
      this.clearAuthentication();
      return of(void 0);
    }

    return this.http
      .post(
        `${this.apiUrl}/logout`,
        {},
        { headers: this.createHeaders(credentials), responseType: 'text' },
      )
      .pipe(
        map(() => void 0),
        catchError(() => of(void 0)),
        finalize(() => this.clearAuthentication()),
      );
  }

  clearAuthentication(): void {
    sessionStorage.removeItem(this.storageKey);
    this.currentUser.set(null);
    this.isAuthenticated.set(false);
  }

  getAuthorizationHeaders(): import('@angular/common/http').HttpHeaders {
    const credentials = this.getCredentials();

    if (!credentials) {
      throw new Error('Please sign in first.');
    }

    return this.createHeaders(credentials);
  }
}
