import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, WritableSignal, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, finalize } from 'rxjs';

import { FriendService } from '../../services/friend.service';
import {
  AchievementComparison,
  ComparedGame,
  FriendComparison,
  FriendList,
  FriendRequests,
  FriendSyncResult,
  SiteFriend,
  SteamFriend,
  UserSearchResult
} from '../../models/friend.model';

type CompareTab = 'shared' | 'onlyMine' | 'onlyTheirs';
type AchievementFilter = 'all' | 'both' | 'onlyMine' | 'onlyTheirs' | 'neither';

/**
 * Steam friends: sync the list from Steam, pick a friend, and compare
 * libraries (shared games, playtime) and per-game achievements.
 * /friends shows the list; /friends/:steamId also shows the comparison.
 */
@Component({
  selector: 'app-friends',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './friends.component.html',
  styleUrl: './friends.component.scss'
})
export class FriendsComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly friendService = inject(FriendService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  // Friend list
  list = signal<FriendList | null>(null);
  loadingList = signal(true);
  listError = signal('');
  syncing = signal(false);
  syncError = signal('');
  syncResult = signal<FriendSyncResult | null>(null);
  search = signal('');

  // Friends on this site: user search and friend requests
  requests = signal<FriendRequests>({ incoming: [], outgoing: [] });
  userQuery = signal('');
  userResults = signal<UserSearchResult[]>([]);
  searchingUsers = signal(false);
  hasSearchedUsers = signal(false);
  userSearchError = signal('');
  // Users / requests with an action in flight, so their buttons disable.
  busyUserIds = signal<ReadonlySet<number>>(new Set());
  busyRequestIds = signal<ReadonlySet<number>>(new Set());
  requestError = signal('');

  // Comparison with the selected friend
  selectedId = signal<string | null>(null);
  comparison = signal<FriendComparison | null>(null);
  comparing = signal(false);
  compareError = signal('');
  tab = signal<CompareTab>('shared');
  gameSearch = signal('');

  // Achievements for one shared game
  openAppId = signal<number | null>(null);
  achievements = signal<AchievementComparison | null>(null);
  loadingAchievements = signal(false);
  achievementsError = signal('');
  achievementFilter = signal<AchievementFilter>('all');

  private compareSub?: Subscription;
  private achievementsSub?: Subscription;

  filteredFriends = computed(() => {
    const friends = this.list()?.friends ?? [];
    const term = this.search().trim().toLowerCase();
    return term ? friends.filter(f => (f.personaName || '').toLowerCase().includes(term)) : friends;
  });

  filteredSiteFriends = computed(() => {
    const friends = this.list()?.siteFriends ?? [];
    const term = this.search().trim().toLowerCase();
    return term ? friends.filter(f => f.username.toLowerCase().includes(term)) : friends;
  });

  totalFriends = computed(() =>
    (this.list()?.friends.length ?? 0) + (this.list()?.siteFriends.length ?? 0));

  selectedFriend = computed<SteamFriend | null>(() => {
    const id = this.selectedId();
    if (!id) return null;
    return this.comparison()?.friend ?? this.list()?.friends.find(f => f.steamId === id) ?? null;
  });

  tabGames = computed<ComparedGame[]>(() => {
    const c = this.comparison();
    if (!c) return [];
    const games = c[this.tab()];
    const term = this.gameSearch().trim().toLowerCase();
    return term ? games.filter(g => g.name.toLowerCase().includes(term)) : games;
  });

  filteredAchievements = computed(() => {
    const a = this.achievements();
    if (!a) return [];
    switch (this.achievementFilter()) {
      case 'both': return a.achievements.filter(r => r.mine && r.theirs);
      case 'onlyMine': return a.achievements.filter(r => r.mine && !r.theirs);
      case 'onlyTheirs': return a.achievements.filter(r => !r.mine && r.theirs);
      case 'neither': return a.achievements.filter(r => !r.mine && !r.theirs);
      default: return a.achievements;
    }
  });

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.compareSub?.unsubscribe();
      this.achievementsSub?.unsubscribe();
    });
  }

  ngOnInit(): void {
    this.loadList();
    this.loadRequests();

    this.route.paramMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(params => this.select(params.get('steamId')));
  }

  loadList(): void {
    this.loadingList.set(true);
    this.listError.set('');

    this.friendService
      .list()
      .pipe(finalize(() => this.loadingList.set(false)))
      .subscribe({
        next: list => this.list.set(list),
        error: error => this.listError.set(this.messageFor(error, 'Could not load your friends.'))
      });
  }

  sync(): void {
    if (this.syncing()) return;

    this.syncing.set(true);
    this.syncError.set('');
    this.syncResult.set(null);

    this.friendService
      .sync()
      .pipe(finalize(() => this.syncing.set(false)))
      .subscribe({
        next: result => {
          this.syncResult.set(result);
          this.loadList();
        },
        error: error => this.syncError.set(this.messageFor(error, 'Could not sync your Steam friends.'))
      });
  }

  openFriend(friend: SteamFriend): void {
    this.router.navigate(['/friends', friend.steamId]);
  }

  // ---- Friends on this site ----

  loadRequests(): void {
    this.friendService.requests().subscribe({
      next: requests => this.requests.set(requests),
      error: error => this.requestError.set(this.messageFor(error, 'Could not load your friend requests.'))
    });
  }

  searchUsers(): void {
    const query = this.userQuery().trim();
    if (!query || this.searchingUsers()) return;

    this.searchingUsers.set(true);
    this.hasSearchedUsers.set(true);
    this.userSearchError.set('');

    this.friendService
      .searchUsers(query)
      .pipe(finalize(() => this.searchingUsers.set(false)))
      .subscribe({
        next: results => this.userResults.set(results),
        error: error => {
          this.userResults.set([]);
          this.userSearchError.set(this.messageFor(error, 'Could not search for users.'));
        }
      });
  }

  sendRequest(user: UserSearchResult): void {
    if (this.busyUserIds().has(user.userId)) return;
    this.setBusy(this.busyUserIds, user.userId, true);
    this.requestError.set('');

    this.friendService
      .sendRequest(user.userId)
      .pipe(finalize(() => this.setBusy(this.busyUserIds, user.userId, false)))
      .subscribe({
        next: updated => {
          this.replaceResult(updated);
          this.loadRequests();
          // They had already sent us one, so this made us friends.
          if (updated.relationship === 'FRIENDS') this.loadList();
        },
        error: error => this.requestError.set(this.messageFor(error, 'Could not send the friend request.'))
      });
  }

  acceptRequest(requestId: number): void {
    if (this.busyRequestIds().has(requestId)) return;
    this.setBusy(this.busyRequestIds, requestId, true);
    this.requestError.set('');

    this.friendService
      .acceptRequest(requestId)
      .pipe(finalize(() => this.setBusy(this.busyRequestIds, requestId, false)))
      .subscribe({
        next: () => {
          this.updateResultForRequest(requestId, 'FRIENDS');
          this.loadRequests();
          this.loadList();
        },
        error: error => {
          this.requestError.set(this.messageFor(error, 'Could not accept the friend request.'));
          this.loadRequests();
        }
      });
  }

  // Declines a received request or cancels a sent one.
  removeRequest(requestId: number): void {
    if (this.busyRequestIds().has(requestId)) return;
    this.setBusy(this.busyRequestIds, requestId, true);
    this.requestError.set('');

    this.friendService
      .deleteRequest(requestId)
      .pipe(finalize(() => this.setBusy(this.busyRequestIds, requestId, false)))
      .subscribe({
        next: () => {
          this.updateResultForRequest(requestId, 'NONE');
          this.loadRequests();
        },
        error: error => {
          this.requestError.set(this.messageFor(error, 'Could not update the friend request.'));
          this.loadRequests();
        }
      });
  }

  // Library comparison needs both accounts linked to Steam.
  canCompare(friend: SiteFriend): boolean {
    return !!this.list()?.steamLinked && !!friend.steamId;
  }

  openSiteFriend(friend: SiteFriend): void {
    if (this.canCompare(friend)) {
      this.router.navigate(['/friends', friend.steamId]);
    }
  }

  closeComparison(): void {
    this.router.navigate(['/friends']);
  }

  setTab(tab: CompareTab): void {
    this.tab.set(tab);
    this.closeAchievements();
  }

  toggleAchievements(game: ComparedGame): void {
    const friendId = this.selectedId();
    if (!friendId) return;

    if (this.openAppId() === game.appId) {
      this.closeAchievements();
      return;
    }

    this.achievementsSub?.unsubscribe();
    this.openAppId.set(game.appId);
    this.achievements.set(null);
    this.achievementsError.set('');
    this.achievementFilter.set('all');
    this.loadingAchievements.set(true);

    this.achievementsSub = this.friendService
      .compareAchievements(friendId, game.appId)
      .pipe(finalize(() => this.loadingAchievements.set(false)))
      .subscribe({
        next: result => this.achievements.set(result),
        error: error => this.achievementsError.set(this.messageFor(error, 'Could not load achievements.'))
      });
  }

  // ---- Display helpers ----

  hours(minutes: number | null | undefined): string {
    if (!minutes) return '0 h';
    const h = minutes / 60;
    if (h < 1) return `${minutes} min`;
    return `${h < 10 ? h.toFixed(1) : Math.round(h).toLocaleString()} h`;
  }

  // Share of the bar for one side of a shared game (0–100).
  share(mine: number | null, theirs: number | null): number {
    const total = (mine ?? 0) + (theirs ?? 0);
    return total === 0 ? 50 : Math.round(((mine ?? 0) / total) * 100);
  }

  percent(count: number, total: number): number {
    return total === 0 ? 0 : Math.round((count / total) * 100);
  }

  displayName(friend: SteamFriend | null): string {
    return friend?.personaName || 'Steam friend';
  }

  trackFriend = (_: number, f: SteamFriend) => f.steamId;
  trackSiteFriend = (_: number, f: SiteFriend) => f.userId;
  trackGame = (_: number, g: ComparedGame) => g.appId;

  // ---- Internals ----

  private select(steamId: string | null): void {
    this.compareSub?.unsubscribe();
    this.closeAchievements();
    this.selectedId.set(steamId);
    this.comparison.set(null);
    this.compareError.set('');
    this.gameSearch.set('');
    this.tab.set('shared');

    if (!steamId) return;

    this.comparing.set(true);
    this.compareSub = this.friendService
      .compare(steamId)
      .pipe(finalize(() => this.comparing.set(false)))
      .subscribe({
        next: comparison => {
          this.comparison.set(comparison);
          // Start on a tab that has something in it.
          if (comparison.shared.length === 0) {
            this.tab.set(comparison.onlyTheirs.length > 0 ? 'onlyTheirs' : 'onlyMine');
          }
        },
        error: error => this.compareError.set(this.messageFor(error, 'Could not compare libraries.'))
      });
  }

  private setBusy(ids: WritableSignal<ReadonlySet<number>>, id: number, busy: boolean): void {
    const next = new Set(ids());
    if (busy) next.add(id); else next.delete(id);
    ids.set(next);
  }

  private replaceResult(updated: UserSearchResult): void {
    this.userResults.update(results => results.map(r => (r.userId === updated.userId ? updated : r)));
  }

  // Keeps the search results in step after acting on a request from the requests panel.
  private updateResultForRequest(requestId: number, relationship: 'FRIENDS' | 'NONE'): void {
    this.userResults.update(results => results.map(r =>
      r.requestId === requestId ? { ...r, relationship, requestId: null } : r));
  }

  private closeAchievements(): void {
    this.achievementsSub?.unsubscribe();
    this.openAppId.set(null);
    this.achievements.set(null);
    this.achievementsError.set('');
    this.loadingAchievements.set(false);
  }

  private messageFor(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401) return 'Your session has expired. Please sign in again.';
      if (error.status === 0) return 'Could not reach the server. Is the backend running?';
      const apiMessage = error.error?.message;
      if (typeof apiMessage === 'string' && apiMessage) return apiMessage;
    }
    return fallback;
  }
}
