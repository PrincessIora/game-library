import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from './services/auth.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="topbar" *ngIf="!isAuthRoute">
      <a class="brand" routerLink="/home">
        <span class="brand-icon">✿</span>
        <span>pixel <span class="brand-highlight">garden</span></span>
      </a>

      <nav>
        <a routerLink="/home" routerLinkActive="active">Dashboard</a>
        <a routerLink="/games/search" routerLinkActive="active">Find games</a>
        <a routerLink="/collection" routerLinkActive="active">My Collection</a>
        <a routerLink="/play-next" routerLinkActive="active">Play next</a>
        <a routerLink="/goals" routerLinkActive="active">Goals</a>
        <a routerLink="/friends" routerLinkActive="active">Friends</a>


      </nav>

      <a class="profile-link" routerLink="/login" title="Account">♡</a>

      <ng-container *ngIf="authService.isAuthenticated(); else guestLinks">
        <span class="nav-username"> ♡ {{ authService.currentUser()?.username }} </span>

        <button type="button" class="nav-logout" (click)="logout()">Log out</button>
      </ng-container>

      <ng-template #guestLinks>
        <a routerLink="/login">Sign in</a>
        <a routerLink="/register">Register</a>
      </ng-template>
    </header>

    <main>
      <router-outlet />
    </main>
  `,
  styles: [
    `
      .topbar {
        min-height: 76px;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 24px;
        padding: 0 max(24px, calc((100% - 1120px) / 2));
        background: rgba(25, 22, 37, 0.92);
        border-bottom: 1px solid #3a334e;
      }

      .brand {
        display: flex;
        align-items: center;
        gap: 10px;
        color: #f7f1ff;
        font-size: 1.15rem;
        font-weight: 800;
        white-space: nowrap;
      }

      .brand-icon {
        color: #ffb8d2;
        font-size: 1.5rem;
      }
      .brand-highlight {
        color: #c8b6ff;
      }

      nav {
        display: flex;
        gap: 24px;
        align-items: center;
      }

      nav a {
        color: #b6adc9;
        font-weight: 700;
      }
      nav a.active,
      nav a:hover {
        color: #ffb8d2;
      }

      .profile-link {
        display: grid;
        place-items: center;
        width: 40px;
        height: 40px;
        border-radius: 50%;
        background: #2b263d;
        font-size: 1.4rem;
      }

      @media (max-width: 520px) {
        .topbar {
          padding: 16px;
          flex-wrap: wrap;
        }
        nav {
          gap: 14px;
          order: 3;
          width: 100%;
        }
      }
    `,
  ],
})
export class AppComponent {
  isAuthRoute = true;

  constructor(
    public authService: AuthService,
    private router: Router,
  ) {
    this.updateAuthRoute();

    this.router.events
      .pipe(filter((event) => event instanceof NavigationEnd))
      .subscribe(() => this.updateAuthRoute());
  }

  private updateAuthRoute(): void {
    this.isAuthRoute =
      this.router.url.startsWith('/login') ||
      this.router.url.startsWith('/register') ||
      this.router.url === '/';
  }

  ngOnInit(): void {
    this.authService.checkSession().subscribe();
  }

  logout(): void {
    this.authService.logout().subscribe(() => {
      this.router.navigate(['/login']);
    });
  }
}
