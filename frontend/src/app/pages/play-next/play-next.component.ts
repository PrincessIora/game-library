import { CommonModule } from '@angular/common';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';

import { PlayNextService } from '../../services/play-next.service';
import { CollectionService } from '../../services/collection.service';
import { PlayNextResponse, PlayNextSuggestion } from '../../models/play-next.model';

interface HoursOption {
  label: string;
  value: number | null;
}

@Component({
  selector: 'app-play-next',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './play-next.component.html',
  styleUrl: './play-next.component.scss'
})
export class PlayNextComponent implements OnInit {
  readonly hoursOptions: HoursOption[] = [
    { label: 'Any length', value: null },
    { label: 'An evening (≤ 5 h)', value: 5 },
    { label: 'A weekend (≤ 15 h)', value: 15 },
    { label: 'A few weeks (≤ 40 h)', value: 40 },
  ];

  // Filters
  maxHours = signal<number | null>(null);
  genre = signal('');
  includeStarted = signal(true);
  includeWishlist = signal(false);
  genreOptions = signal<string[]>([]);

  result = signal<PlayNextResponse | null>(null);
  pick = signal<PlayNextSuggestion | null>(null);
  loading = signal(false);
  errorMessage = signal('');
  starting = signal(false);
  startedMessage = signal('');

  // Entries already shown this session, so "pick again" finds something new.
  private seen = new Set<number>();

  constructor(
    private playNextService: PlayNextService,
    private collectionService: CollectionService
  ) {}

  ngOnInit(): void {
    this.collectionService.getFilterOptions().subscribe({
      next: options => this.genreOptions.set(options.genres ?? []),
      error: error => console.error('Could not load genres:', error)
    });
  }

  // Changing a filter starts the "already seen" list over.
  onFilterChange(): void {
    this.seen.clear();
  }

  pickGame(): void {
    if (this.loading()) return;
    this.loading.set(true);
    this.errorMessage.set('');
    this.startedMessage.set('');

    this.playNextService.suggest({
      maxHours: this.maxHours(),
      genre: this.genre(),
      includeStarted: this.includeStarted(),
      includeWishlist: this.includeWishlist(),
      exclude: [...this.seen]
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: response => {
          if (response.cycled) this.seen.clear();
          this.result.set(response);
          this.pick.set(response.pick);
          if (response.pick) this.seen.add(response.pick.game.id);
        },
        error: error => {
          console.error('Could not pick a game:', error);
          this.errorMessage.set(error instanceof HttpErrorResponse && error.status !== 401
            ? 'Could not pick a game right now. Please try again.'
            : 'Please sign in to get a suggestion.');
        }
      });
  }

  choose(alternative: PlayNextSuggestion): void {
    const current = this.pick();
    const result = this.result();
    if (!current || !result) return;

    this.seen.add(alternative.game.id);
    this.startedMessage.set('');
    this.pick.set(alternative);
    this.result.set({
      ...result,
      alternatives: result.alternatives.map(a => a === alternative ? current : a)
    });
  }

  startPlaying(): void {
    const pick = this.pick();
    if (!pick || this.starting()) return;

    this.starting.set(true);
    this.collectionService.updateGame(pick.game.id, { playStatus: 'PLAYING' })
      .pipe(finalize(() => this.starting.set(false)))
      .subscribe({
        next: updated => {
          this.pick.set({ ...pick, game: updated });
          this.startedMessage.set(`${updated.gameName} is now marked as currently playing. Have fun! ♡`);
        },
        error: () => this.errorMessage.set('Could not update the play status. Please try again.')
      });
  }

  hoursLabel(s: PlayNextSuggestion): string {
    const total = s.game.hoursToBeat;
    if (total === null) return 'Length unknown';
    const left = s.hoursRemaining ?? total;
    const played = s.game.playtimeMinutes ? s.game.playtimeMinutes / 60 : 0;
    if (played > 0 && left < total) {
      return left < 1 ? 'Almost done!' : `~${Math.round(left)} h left of ~${total} h`;
    }
    return `~${total} h to beat`;
  }
}
