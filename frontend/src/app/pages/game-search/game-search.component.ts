
import { CommonModule } from '@angular/common';
import { Component, signal  } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';

import { SteamService } from '../../services/steam.service';
import { SteamGame } from '../../models/steam-game.model';

@Component({
  selector: 'app-game-search',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="page">
      <p class="eyebrow">✧ FIND YOUR NEXT FAVORITE</p>
      <h1>Game <span>discovery</span> ♡</h1>
      <p class="muted">
        Search Steam and find your next adventure.
      </p>

      <form class="search-row" (ngSubmit)="search()">
        <span aria-hidden="true">⌕</span>

        <input
          name="query"
          [(ngModel)]="query"
          aria-label="Search games"
          placeholder="Try Stardew Valley..."
        />

        <button
          class="button"
          type="submit"
          [disabled]="loading() || !query.trim()">
          {{ loading() ? 'Searching...' : 'Search' }}
        </button>
      </form>

      <p class="error" *ngIf="errorMessage" role="alert">
        {{ errorMessage() }}
      </p>

      <div class="result-heading" *ngIf="hasSearched() && !loading() && !errorMessage()">
        <h2>{{ games().length }} results found</h2>
        <span class="pill">Steam search</span>
      </div>

      <div class="loading card" *ngIf="loading()" role="status">
        <span class="spinner"></span>
        <p>Looking for games... ✨</p>
      </div>

      <div class="grid" *ngIf="!loading() && games().length > 0">
        <a
          class="game-card card"
          *ngFor="let game of games()"
          [routerLink]="['/games', game.steamAppId]">

          <div class="cover">
            <img
              *ngIf="game.imageUrl"
              [src]="game.imageUrl"
              [alt]="game.name + ' cover'"
              loading="lazy"
            />
            <span class="no-cover" *ngIf="!game.imageUrl">🎮</span>
          </div>

          <div class="game-info">
            <span class="pill">Steam game</span>
            <h3>{{ game.name }}</h3>
            <p class="muted">App ID: {{ game.steamAppId }}</p>
            <span class="details-link">View details →</span>
          </div>
        </a>
      </div>

      <div
        class="card empty"
        *ngIf="hasSearched() && !loading() && !errorMessage() && games().length === 0">
        <span>🌱</span>
        <h3>No games found</h3>
        <p class="muted">Try another title or search term.</p>
      </div>

      <div class="card empty initial" *ngIf="!hasSearched && !loading">
        <span>🎮</span>
        <h3>What would you like to play?</h3>
        <p class="muted">Enter a game title above to start exploring.</p>
      </div>
    </div>
  `,
  styles: [`
    h1 span { color: var(--pink); }

    .search-row {
      display: flex;
      align-items: center;
      gap: 12px;
      margin: 28px 0 32px;
      padding: 10px 12px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 16px;
    }

    .search-row > span {
      font-size: 1.7rem;
      color: var(--lavender);
    }

    .search-row input {
      flex: 1;
      min-width: 0;
      border: 0;
      outline: 0;
      background: transparent;
      color: var(--text);
      padding: 8px;
    }

    .search-row button:disabled {
      cursor: not-allowed;
      opacity: 0.6;
    }

    .result-heading {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
      margin-bottom: 18px;
    }

    .result-heading h2 { font-size: 1.2rem; }

    .game-card {
      padding: 0;
      overflow: hidden;
      color: var(--text);
      transition: transform 0.15s ease, border-color 0.15s ease;
    }

    .game-card:hover {
      transform: translateY(-4px);
      border-color: var(--lavender);
    }

    .cover {
      height: 190px;
      display: grid;
      place-items: center;
      overflow: hidden;
      background: linear-gradient(135deg, #38304d, #674969);
    }

    .cover img {
      width: 100%;
      height: 100%;
      object-fit: cover;
    }

    .no-cover { font-size: 3.5rem; }

    .game-info { padding: 18px; }
    .game-info h3 { margin: 12px 0 6px; }
    .game-info p { font-size: 0.85rem; margin-bottom: 12px; }
    .details-link { color: var(--pink); font-weight: 800; }

    .empty, .loading {
      text-align: center;
      padding: 42px 20px;
    }

    .empty > span { font-size: 2.5rem; }
    .empty h3 { margin-bottom: 8px; }
    .empty p { margin-bottom: 0; }
    .initial { margin-top: 12px; }

    .error {
      color: var(--danger);
      background: #3b2435;
      border-radius: 12px;
      padding: 14px;
    }

    .spinner {
      display: inline-block;
      width: 26px;
      height: 26px;
      border: 3px solid var(--border);
      border-top-color: var(--pink);
      border-radius: 50%;
      animation: spin 0.8s linear infinite;
    }

    @keyframes spin {
      to { transform: rotate(360deg); }
    }

    @media (max-width: 480px) {
      .search-row { flex-wrap: wrap; }
      .search-row input { flex-basis: 70%; }
      .search-row button { width: 100%; }
    }
  `]
})
export class GameSearchComponent {
  query = '';
  games = signal<SteamGame[]>([]);
  loading = signal(false);
  hasSearched = signal(false);
  errorMessage = signal('');

  constructor(private steamService: SteamService) {}

  search(): void {
    const term = this.query.trim();

    if (!term || this.loading()) {
      return;
    }

    this.loading.set(true);
    this.hasSearched.set(true);
    this.errorMessage.set('');
    this.games.set([]);

    this.steamService.searchGames(term)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (results) => {
          this.games.set(results ?? []);
        },
        error: (error) => {
          console.error('Steam game search failed:', error);
          this.errorMessage.set(
            'We could not load games. Please check the backend connection and try again.');
        }
      });
  }
}
