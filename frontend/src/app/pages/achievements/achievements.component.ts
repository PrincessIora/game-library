import { CommonModule } from '@angular/common';
import { Component, OnInit, WritableSignal, computed, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';

import { SteamService } from '../../services/steam.service';
import { AuthService } from '../../services/auth.service';
import { UserAchievementService } from '../../services/user-achievement.service';
import { SteamAccountService } from '../../services/steam-account.service';
import { Achievement } from '../../models/achievement.model';
import { UserAchievementProgress } from '../../models/user-achievement.model';
import { SteamAchievementImport, SteamGameStats } from '../../models/steam-account.model';

export type AchievementSort = 'default' | 'rarest' | 'common';

// Below this share of players an achievement gets a "Rare" tag.
const RARE_PERCENT = 10;

@Component({
  selector: 'app-achievements',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './achievements.html',
  styleUrl: './achievements.scss',
})
export class AchievementsComponent implements OnInit {
  appId = 0;

  gameTitle = signal('');
  achievements = signal<Achievement[]>([]);
  loading = signal(false);
  errorMessage = signal('');

  // The signed-in user's progress, keyed by Steam apiName.
  progress = signal<Map<string, UserAchievementProgress>>(new Map());
  progressError = signal('');
  // apiNames with a save in flight, to disable their buttons.
  saving = signal<Set<string>>(new Set());

  // Steam: whether the user linked an account, the result of importing
  // their unlocks for this game, and their stats for it.
  steamLinked = signal(false);
  steamImporting = signal(false);
  steamImport = signal<SteamAchievementImport | null>(null);
  steamImportError = signal('');
  steamStats = signal<SteamGameStats | null>(null);

  sort = signal<AchievementSort>('default');
  readonly rarePercent = RARE_PERCENT;

  search = signal('');
  showHidden = signal(false);
  // Hidden achievements the user has individually chosen to reveal.
  revealed = signal<Set<string>>(new Set());

  hiddenCount = computed(() => this.achievements().filter(a => a.hidden).length);

  completedCount = computed(() =>
    this.achievements().filter(a => this.isCompleted(a)).length);

  completionPercent = computed(() => {
    const total = this.achievements().length;
    return total ? Math.round(this.completedCount() / total * 100) : 0;
  });

  hasRarity = computed(() => this.achievements().some(a => a.globalPercent != null));

  filteredAchievements = computed(() => {
    const term = this.search().trim().toLowerCase();
    const matching = !term ? this.achievements() : this.achievements().filter(a => {
      // Don't let searching leak the text of hidden achievements still masked.
      if (this.isMasked(a)) return false;
      return a.name.toLowerCase().includes(term)
        || a.description.toLowerCase().includes(term);
    });

    const sort = this.sort();
    if (sort === 'default') return matching;

    // Unknown rarity always sorts last.
    const dir = sort === 'rarest' ? 1 : -1;
    return [...matching].sort((a, b) => {
      if (a.globalPercent == null) return b.globalPercent == null ? 0 : 1;
      if (b.globalPercent == null) return -1;
      return (a.globalPercent - b.globalPercent) * dir;
    });
  });

  constructor(
    private route: ActivatedRoute,
    private steamService: SteamService,
    private userAchievementService: UserAchievementService,
    private steamAccountService: SteamAccountService,
    public authService: AuthService,
  ) {}

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));

    if (!Number.isInteger(id) || id <= 0) {
      this.errorMessage.set('This game has an invalid Steam App ID.');
      return;
    }

    this.appId = id;
    this.loadGameTitle();
    this.loadAchievements();
    this.loadProgress();
    this.loadSteam();
  }

  // If the user linked Steam, pull in their unlocks and stats for this game.
  private loadSteam(): void {
    if (!this.authService.isAuthenticated()) return;

    this.steamAccountService.getAccount().subscribe({
      next: (account) => {
        this.steamLinked.set(!!account);
        if (account) {
          this.importFromSteam();
          this.loadSteamStats();
        }
      },
      error: () => this.steamLinked.set(false),
    });
  }

  importFromSteam(): void {
    if (this.steamImporting()) return;

    this.steamImporting.set(true);
    this.steamImportError.set('');

    this.steamAccountService
      .importAchievements(this.appId)
      .pipe(finalize(() => this.steamImporting.set(false)))
      .subscribe({
        next: (result) => {
          this.steamImport.set(result);
          if (result.imported > 0) this.loadProgress();
        },
        error: (error) => {
          console.error('Steam achievement import failed:', error);
          this.steamImportError.set(error.error?.message ?? 'Could not check Steam for your achievements.');
        },
      });
  }

  private loadSteamStats(): void {
    this.steamAccountService.getGameStats(this.appId).subscribe({
      next: (stats) => this.steamStats.set(stats),
      // Stats are extra; failing quietly leaves the section hidden.
      error: () => this.steamStats.set(null),
    });
  }

  isFromSteam(achievement: Achievement): boolean {
    return this.progress().get(achievement.apiName)?.fromSteam ?? false;
  }

  isRare(achievement: Achievement): boolean {
    return achievement.globalPercent != null && achievement.globalPercent < RARE_PERCENT;
  }

  onSortChange(event: Event): void {
    this.sort.set((event.target as HTMLSelectElement).value as AchievementSort);
  }

  loadAchievements(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.steamService
      .getAchievements(this.appId)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (achievements) => this.achievements.set(achievements ?? []),
        error: (error) => {
          console.error('Failed to load achievements:', error);
          this.errorMessage.set(
            'Could not load achievements. Check that the backend is running and try again.',
          );
        },
      });
  }

  loadProgress(): void {
    if (!this.authService.isAuthenticated()) return;

    this.progressError.set('');
    this.userAchievementService.getMyProgress(this.appId).subscribe({
      next: (entries) =>
        this.progress.set(new Map(entries.map(e => [e.apiName, e]))),
      error: (error) => {
        console.error('Failed to load achievement progress:', error);
        this.progressError.set('Could not load your saved progress.');
      },
    });
  }

  private loadGameTitle(): void {
    // The title is only decorative here, so failures are ignored.
    this.steamService.getGameDetails(this.appId).subscribe({
      next: (details) => this.gameTitle.set(details?.name ?? ''),
      error: () => {},
    });
  }

  isCompleted(achievement: Achievement): boolean {
    return this.progress().get(achievement.apiName)?.completed ?? false;
  }

  completedAt(achievement: Achievement): string | null {
    return this.progress().get(achievement.apiName)?.completedAt ?? null;
  }

  isSaving(achievement: Achievement): boolean {
    return this.saving().has(achievement.apiName);
  }

  toggleCompleted(achievement: Achievement): void {
    if (!this.authService.isAuthenticated() || this.isSaving(achievement)) return;

    const apiName = achievement.apiName;
    this.updateSet(this.saving, set => set.add(apiName));
    this.progressError.set('');

    this.userAchievementService
      .setCompleted(this.appId, { apiName, completed: !this.isCompleted(achievement) })
      .pipe(finalize(() => this.updateSet(this.saving, set => set.delete(apiName))))
      .subscribe({
        next: (saved) => {
          const next = new Map(this.progress());
          next.set(saved.apiName, saved);
          this.progress.set(next);
        },
        error: (error) => {
          console.error('Failed to save achievement:', error);
          this.progressError.set(
            error.status === 401
              ? 'Your session has expired. Please sign in again.'
              : error.error?.message ?? 'Could not save that change. Please try again.',
          );
        },
      });
  }

  // Completed hidden achievements are no longer a spoiler for this user.
  isMasked(achievement: Achievement): boolean {
    return achievement.hidden
      && !this.showHidden()
      && !this.revealed().has(achievement.apiName)
      && !this.isCompleted(achievement);
  }

  reveal(achievement: Achievement): void {
    this.updateSet(this.revealed, set => set.add(achievement.apiName));
  }

  onSearch(event: Event): void {
    this.search.set((event.target as HTMLInputElement).value);
  }

  trackByApiName(_: number, achievement: Achievement): string {
    return achievement.apiName;
  }

  toggleShowHidden(): void {
    this.showHidden.update(v => !v);
  }

  private updateSet(target: WritableSignal<Set<string>>, change: (set: Set<string>) => void): void {
    const next = new Set(target());
    change(next);
    target.set(next);
  }
}
