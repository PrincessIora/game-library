
import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-auth',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './auth.component.html',
  styleUrl: './auth.component.scss'
})
export class AuthComponent {
  username = '';
  password = '';
  confirmPassword = '';

  isRegister = false;
  loading = false;
  errorMessage = '';
  successMessage = '';

  constructor(
    private authService: AuthService,
    private router: Router,
    private route: ActivatedRoute
  ) {
    this.route.queryParamMap.subscribe(params => {
      const path = this.route.snapshot.routeConfig?.path;
      this.isRegister =
        path === 'register' || params.get('mode') === 'register';
      this.errorMessage = '';
      this.successMessage = '';
    });
  }

  submit(): void {
    this.errorMessage = '';
    this.successMessage = '';

    const username = this.username.trim();

    if (!username || !this.password) {
      this.errorMessage = 'Please enter your username and password.';
      return;
    }

    if (this.isRegister && this.password.length < 6) {
      this.errorMessage = 'Password must be at least 6 characters.';
      return;
    }

    if (this.isRegister && this.password !== this.confirmPassword) {
      this.errorMessage = 'Your passwords do not match.';
      return;
    }

    this.loading = true;

    if (this.isRegister) {
      this.authService.register({
        username,
        password: this.password
      }).subscribe({
        next: () => {
          this.authService.login({
            username,
            password: this.password
          }).subscribe({
            next: () => this.router.navigate(['/home']),
            error: () => {
              this.loading = false;
              this.isRegister = false;
              this.password = '';
              this.confirmPassword = '';
              this.successMessage =
                'Account created! Please sign in with your new account.';
            },
            complete: () => {
              this.loading = false;
            }
          });
        },
        error: error => {
          this.loading = false;
          this.errorMessage =
            typeof error.error === 'string'
              ? error.error
              : error.status === 409
                ? 'That username is already taken.'
                : 'Registration failed. Please try again.';
        }
      });

      return;
    }

    this.authService.login({
      username,
      password: this.password
    }).subscribe({
      next: () => this.router.navigate(['/home']),
      error: error => {
        this.loading = false;
        this.errorMessage =
          error.status === 401
            ? 'Incorrect username or password.'
            : 'Could not sign in. Check that the backend is running.';
      },
      complete: () => {
        this.loading = false;
      }
    });
  }
}
