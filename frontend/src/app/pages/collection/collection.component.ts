
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Subject,
  catchError,
  debounce,
  finalize,
  map,
  of,
  switchMap,
  tap,
  timer
} from 'rxjs';

import { CollectionService } from '../../services/collection.service';
import { SteamSyncComponent } from '../../components/steam-sync/steam-sync.component';
import { SteamUrlPipe } from '../../pipes/steam-url.pipe';
import {
  ApiError,
  CollectionEntry,
  CollectionQuery,
  CollectionSortField,
  OwnershipStatus,
  PlayStatus,
  SortDirection
} from '../../models/collection.model';

const SEARCH_MAX_LENGTH = 100;
const SEARCH_DEBOUNCE_MS = 300;

type LoadResult =
  | { entries: CollectionEntry[] }
  | { error: unknown };

@Component({
  selector: 'app-collection',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, SteamSyncComponent, SteamUrlPipe],
  templateUrl: './collection.component.html',
  styleUrl: './collection.component.scss'
})
export class CollectionComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);

  entries = signal<CollectionEntry[]>([]);
  loading = signal(false);
  hasLoaded = signal(false);
  errorMessage = signal('');
  actionError = signal('');
  removingId = signal<number | null>(null);
  updatingId = signal<number | null>(null);

  // Time-to-beat editor: the entry being edited and the typed value.
  editingHoursId = signal<number | null>(null);
  hoursDraft = signal<number | null>(null);

  // Filter state
  search = signal('');
  platform = signal('');
  genre = signal('');
  ownershipFilter = signal<OwnershipStatus | ''>('');
  playFilter = signal<PlayStatus | ''>('');
  sortField = signal<CollectionSortField>('title');
  sortDirection = signal<SortDirection>('asc');

  genreOptions = signal<string[]>([]);
  platformOptions = signal<string[]>([]);
  filterOptionsError = signal(false);

  readonly searchMaxLength = SEARCH_MAX_LENGTH;

  readonly ownershipOptions: OwnershipStatus[] = [
    'OWNED',
    'WANTED',
    'BORROWED'
  ];

  readonly playOptions: PlayStatus[] = [
    'NOT_YET_PLAYED',
    'PLAYING',
    'PLAYED'
  ];

  hasActiveFilters = computed(() =>
    !!this.search().trim() ||
    !!this.platform() ||
    !!this.genre() ||
    !!this.ownershipFilter() ||
    !!this.playFilter()
  );

  searchError = computed(() =>
    this.search().length > SEARCH_MAX_LENGTH
      ? `Search must be ${SEARCH_MAX_LENGTH} characters or fewer.`
      : ''
  );

  private readonly queryRequests = new Subject<{ debounced: boolean }>();

  constructor(private collectionService: CollectionService) {}

  ngOnInit(): void {
    this.queryRequests
      .pipe(
        // Only typing in the search box waits; dropdown changes apply at once.
        debounce(({ debounced }) => timer(debounced ? SEARCH_DEBOUNCE_MS : 0)),
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        // switchMap cancels a slower, stale request when filters change again.
        switchMap(() =>
          this.collectionService.getMyCollection(this.buildQuery()).pipe(
            map((entries): LoadResult => ({ entries: entries ?? [] })),
            catchError(error => of<LoadResult>({ error }))
          )
        ),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(result => {
        this.loading.set(false);
        this.hasLoaded.set(true);

        if ('error' in result) {
          console.error('Could not load collection:', result.error);
          this.errorMessage.set(this.describeLoadError(result.error));
          return;
        }

        this.entries.set(result.entries);
      });

    this.loadCollection();
    this.loadFilterOptions();
  }

  loadCollection(): void {
    if (this.searchError()) return;
    this.queryRequests.next({ debounced: false });
  }

  // New games and genres/platforms may have arrived from Steam.
  onSteamLibrarySynced(): void {
    this.loadCollection();
    this.loadFilterOptions();
  }

  loadFilterOptions(): void {
    this.filterOptionsError.set(false);

    this.collectionService.getFilterOptions()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: options => {
          this.genreOptions.set(options.genres ?? []);
          this.platformOptions.set(options.platforms ?? []);
        },
        error: error => {
          console.error('Could not load filter options:', error);
          this.filterOptionsError.set(true);
        }
      });
  }

  onSearchChange(value: string): void {
    this.search.set(value);
    if (this.searchError()) return;
    this.queryRequests.next({ debounced: true });
  }

  onPlatformChange(value: string): void {
    this.platform.set(value);
    this.loadCollection();
  }

  onGenreChange(value: string): void {
    this.genre.set(value);
    this.loadCollection();
  }

  onOwnershipFilterChange(value: string): void {
    this.ownershipFilter.set(this.isOwnershipStatus(value) ? value : '');
    this.loadCollection();
  }

  onPlayFilterChange(value: string): void {
    this.playFilter.set(this.isPlayStatus(value) ? value : '');
    this.loadCollection();
  }

  onSortChange(value: string): void {
    // value is "<field>:<direction>", e.g. "releaseDate:desc"
    const [field, direction] = value.split(':');

    if (field !== 'title' && field !== 'releaseDate') return;
    if (direction !== 'asc' && direction !== 'desc') return;

    this.sortField.set(field);
    this.sortDirection.set(direction);
    this.loadCollection();
  }

  clearFilters(): void {
    this.search.set('');
    this.platform.set('');
    this.genre.set('');
    this.ownershipFilter.set('');
    this.playFilter.set('');
    this.loadCollection();
  }

  changeOwnership(entry: CollectionEntry, select: HTMLSelectElement): void {
    const value = select.value;
    if (!this.isOwnershipStatus(value)) return;

    this.updateEntry(entry, { ownershipStatus: value }, 'ownership status',
      () => select.value = entry.ownershipStatus);
  }

  changePlayStatus(entry: CollectionEntry, select: HTMLSelectElement): void {
    const value = select.value;
    if (!this.isPlayStatus(value)) return;

    this.updateEntry(entry, { playStatus: value }, 'play status',
      () => select.value = entry.playStatus);
  }

  removeGame(entry: CollectionEntry): void {
    if (this.removingId() !== null) return;

    if (!confirm(`Remove "${entry.gameName}" from your collection?`)) {
      return;
    }

    this.removingId.set(entry.id);
    this.actionError.set('');

    this.collectionService.removeGame(entry.id)
      .pipe(finalize(() => this.removingId.set(null)))
      .subscribe({
        next: () => {
          this.entries.update(items =>
            items.filter(item => item.id !== entry.id)
          );
          // The removed game may have been the last one in a genre/platform.
          this.loadFilterOptions();
        },
        error: error => {
          this.actionError.set(
            this.describeActionError(error, 'Could not remove this game.')
          );
        }
      });
  }

  // ---- Time to beat ----

  ttbLabel(entry: CollectionEntry): string {
    const hours = entry.hoursToBeat;
    const played = this.playedHours(entry);
    const playedText = played > 0 ? ` · ${this.formatHours(played)} played` : '';

    if (hours === null) {
      return played > 0 ? `${this.formatHours(played)} played` : 'Time to beat unknown';
    }
    return `${entry.customHoursToBeat ? '' : '~'}${hours} h to beat${playedText}`;
  }

  ttbTitle(entry: CollectionEntry): string {
    if (entry.customHoursToBeat) return 'Your own estimate';
    if (entry.estimatedHoursToBeat) return "Rough estimate based on the game's genres";
    return 'Not enough information for an estimate yet';
  }

  playtimePercent(entry: CollectionEntry): number {
    if (!entry.hoursToBeat) return 0;
    return Math.min(100, Math.round(this.playedHours(entry) / entry.hoursToBeat * 100));
  }

  startEditHours(entry: CollectionEntry): void {
    this.hoursDraft.set(entry.customHoursToBeat ?? entry.estimatedHoursToBeat);
    this.editingHoursId.set(entry.id);
    this.actionError.set('');
  }

  saveHours(entry: CollectionEntry): void {
    const hours = Number(this.hoursDraft());
    if (!Number.isInteger(hours) || hours < 1 || hours > 1000) {
      this.actionError.set('Hours to beat must be a whole number from 1 to 1000.');
      return;
    }
    this.submitHours(entry, hours);
  }

  resetHours(entry: CollectionEntry): void {
    this.submitHours(entry, null);
  }

  private submitHours(entry: CollectionEntry, hours: number | null): void {
    if (this.updatingId() !== null) return;

    this.updatingId.set(entry.id);
    this.actionError.set('');

    this.collectionService.setHoursToBeat(entry.id, hours)
      .pipe(finalize(() => this.updatingId.set(null)))
      .subscribe({
        next: updated => {
          this.replaceEntry(updated);
          this.editingHoursId.set(null);
        },
        error: error => {
          this.actionError.set(
            this.describeActionError(error, 'Could not save hours to beat.')
          );
        }
      });
  }

  private playedHours(entry: CollectionEntry): number {
    return entry.playtimeMinutes ? entry.playtimeMinutes / 60 : 0;
  }

  private formatHours(hours: number): string {
    return hours < 10 ? `${Math.round(hours * 10) / 10} h` : `${Math.round(hours)} h`;
  }

  formatReleaseDate(value: string | null): string {
    if (!value) return 'Release date unknown';

    const date = new Date(`${value}T00:00:00`);
    return isNaN(date.getTime())
      ? value
      : date.toLocaleDateString(undefined, {
          year: 'numeric',
          month: 'short',
          day: 'numeric'
        });
  }

  ownershipLabel(status: OwnershipStatus): string {
    return status === 'WANTED'
      ? 'Wishlist'
      : status === 'OWNED'
        ? 'Owned'
        : 'Borrowed';
  }

  playLabel(status: PlayStatus): string {
    return status === 'NOT_YET_PLAYED'
      ? 'Not yet played'
      : status === 'PLAYING'
        ? 'Currently playing'
        : 'Played';
  }

  trackById(_: number, entry: CollectionEntry): number {
    return entry.id;
  }

  private updateEntry(
    entry: CollectionEntry,
    change: { ownershipStatus?: OwnershipStatus; playStatus?: PlayStatus },
    label: string,
    revert: () => void
  ): void {
    if (this.updatingId() !== null) {
      revert();
      return;
    }

    this.updatingId.set(entry.id);
    this.actionError.set('');

    this.collectionService.updateGame(entry.id, change)
      .pipe(finalize(() => this.updatingId.set(null)))
      .subscribe({
        next: updated => {
          this.replaceEntry(updated);

          // The entry may no longer match the active status filters.
          if (this.ownershipFilter() || this.playFilter()) {
            this.loadCollection();
          }
        },
        error: error => {
          // Put the select back to the saved value.
          revert();
          this.actionError.set(
            this.describeActionError(error, `Could not update ${label}.`)
          );
        }
      });
  }

  private buildQuery(): CollectionQuery {
    return {
      search: this.search(),
      platform: this.platform(),
      genre: this.genre(),
      ownershipStatus: this.ownershipFilter() || undefined,
      playStatus: this.playFilter() || undefined,
      sort: this.sortField(),
      direction: this.sortDirection()
    };
  }

  private replaceEntry(updated: CollectionEntry): void {
    this.entries.update(items =>
      items.map(item => item.id === updated.id ? updated : item)
    );
  }

  private describeLoadError(error: unknown): string {
    if (!(error instanceof HttpErrorResponse)) {
      return 'Please sign in to view your collection.';
    }

    switch (error.status) {
      case 0:
        return 'We could not reach the server. Check your connection and try again.';
      case 400:
        return this.apiErrorMessage(error) ?? 'Some filters are invalid.';
      case 401:
        return 'Please sign in to view your collection.';
      default:
        return 'We could not load your collection. Please try again.';
    }
  }

  private describeActionError(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401) return 'Your session has expired. Please sign in again.';
      if (error.status === 404) return 'That game is no longer in your collection.';
      return this.apiErrorMessage(error) ?? `${fallback} Please try again.`;
    }

    return `${fallback} Please try again.`;
  }

  // Pulls the most specific message out of the backend's ApiError body.
  private apiErrorMessage(error: HttpErrorResponse): string | null {
    const body = error.error as Partial<ApiError> | string | null;

    if (typeof body === 'string') return body || null;
    if (!body) return null;

    const fieldMessages = Object.values(body.fieldErrors ?? {});
    return fieldMessages.length > 0
      ? fieldMessages.join(' ')
      : body.message ?? null;
  }

  private isOwnershipStatus(value: string): value is OwnershipStatus {
    return this.ownershipOptions.includes(value as OwnershipStatus);
  }

  private isPlayStatus(value: string): value is PlayStatus {
    return this.playOptions.includes(value as PlayStatus);
  }
}
