import { CommonModule } from '@angular/common';
import { Component, computed, effect, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';

import { AuthService } from '../../services/auth.service';
import { StatsService } from '../../services/stats.service';
import { DashboardStats } from '../../models/dashboard-stats.model';
import { GoalService } from '../../services/goal.service';
import { Goal } from '../../models/goal.model';
import { ActivityFeedComponent } from '../../components/activity-feed/activity-feed.component';

interface Segment {
  key: string;
  label: string;
  count: number;
  percent: number;
}

// How many open goals the dashboard previews.
const GOALS_PREVIEW = 3;

// How many games to show in the per-game progress list before "show all".
const GAMES_PREVIEW = 6;

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [CommonModule, RouterLink, ActivityFeedComponent],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class HomeComponent {
  stats = signal<DashboardStats | null>(null);
  loading = signal(false);
  errorMessage = signal('');
  showAllGames = signal(false);
  goals = signal<Goal[] | null>(null);

  // Overdue first, then the soonest deadline, then the rest.
  activeGoals = computed(() => (this.goals() ?? [])
    .filter(g => g.status !== 'COMPLETED')
    .sort((a, b) => (a.daysLeft ?? Infinity) - (b.daysLeft ?? Infinity))
    .slice(0, GOALS_PREVIEW));

  completedGoalCount = computed(() =>
    (this.goals() ?? []).filter(g => g.status === 'COMPLETED').length);

  // Fixed order: Played, Playing, Not yet played. Colours are bound to the
  // key in home.scss, so they never shift when a count is zero.
  playSegments = computed<Segment[]>(() => {
    const c = this.stats()?.collection;
    if (!c) return [];
    return [
      { key: 'played', label: 'Played', count: c.played, percent: this.pct(c.played, c.total) },
      { key: 'playing', label: 'Playing', count: c.playing, percent: this.pct(c.playing, c.total) },
      { key: 'not-yet', label: 'Not yet played', count: c.notYetPlayed, percent: this.pct(c.notYetPlayed, c.total) },
    ];
  });

  visibleGames = computed(() => {
    const games = this.stats()?.games ?? [];
    return this.showAllGames() ? games : games.slice(0, GAMES_PREVIEW);
  });

  hiddenGameCount = computed(() =>
    Math.max(0, (this.stats()?.games.length ?? 0) - GAMES_PREVIEW));

  // Genre bars are scaled to the most common genre, not the collection size.
  maxGenreCount = computed(() =>
    Math.max(1, ...(this.stats()?.topGenres ?? []).map(g => g.count)));

  constructor(
    public authService: AuthService,
    private statsService: StatsService,
    private goalService: GoalService,
  ) {
    // Reload when the user signs in or out without leaving the page.
    effect(() => {
      const signedIn = this.authService.isAuthenticated();
      untracked(() => {
        if (signedIn) {
          this.loadStats();
          this.loadGoals();
        } else {
          this.stats.set(null);
          this.goals.set(null);
        }
      });
    });
  }

  loadStats(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.statsService
      .getDashboard()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (stats) => this.stats.set(stats),
        error: (error) => {
          console.error('Failed to load dashboard stats:', error);
          this.errorMessage.set(
            error.status === 401
              ? 'Your session has expired. Please sign in again.'
              : 'Could not load your stats. Check that the backend is running and try again.',
          );
        },
      });
  }

  loadGoals(): void {
    this.goalService.getGoals().subscribe({
      next: goals => this.goals.set(goals),
      error: error => {
        console.error('Failed to load goals:', error);
        this.goals.set([]);
      },
    });
  }

  toggleShowAllGames(): void {
    this.showAllGames.update(v => !v);
  }

  private pct(part: number, whole: number): number {
    return whole ? Math.round(part / whole * 1000) / 10 : 0;
  }
}
