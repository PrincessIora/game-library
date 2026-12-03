import { CommonModule } from '@angular/common';
import { Component, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';

import { ActivityService } from '../../services/activity.service';
import { Activity } from '../../models/activity.model';

/** What happened, split so the game title can be rendered as a link. */
interface ActivityText {
  before: string;
  game: string | null;
  after: string;
}

const PAGE_SIZE = 15;

// The signed-in user's activity plus their site friends', newest first.
@Component({
  selector: 'app-activity-feed',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './activity-feed.component.html',
  styleUrl: './activity-feed.component.scss'
})
export class ActivityFeedComponent implements OnInit {
  items = signal<Activity[]>([]);
  nextBeforeId = signal<number | null>(null);
  friendCount = signal(0);
  loading = signal(false);
  loaded = signal(false);
  errorMessage = signal('');

  constructor(private activityService: ActivityService) {}

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.load(null);
  }

  loadMore(): void {
    const before = this.nextBeforeId();
    if (before !== null) this.load(before);
  }

  private load(before: number | null): void {
    if (this.loading()) return;
    this.loading.set(true);
    this.errorMessage.set('');

    this.activityService
      .getFeed(before, PAGE_SIZE)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: feed => {
          this.items.update(items => before === null ? feed.items : [...items, ...feed.items]);
          this.nextBeforeId.set(feed.nextBeforeId);
          this.friendCount.set(feed.friendCount);
          this.loaded.set(true);
        },
        error: error => {
          console.error('Could not load activity:', error);
          this.errorMessage.set('Could not load recent activity.');
        }
      });
  }

  who(a: Activity): string {
    return a.mine ? 'You' : a.username;
  }

  text(a: Activity): ActivityText {
    const game = a.gameTitle;
    const count = a.itemCount ?? 1;

    switch (a.type) {
      case 'GAME_ADDED':
        if (a.detail === 'WANTED') return { before: 'added ', game, after: ' to the wishlist' };
        if (a.detail === 'BORROWED') return { before: 'borrowed ', game, after: '' };
        return { before: 'added ', game, after: ' to the collection' };
      case 'STARTED_PLAYING':
        return { before: 'started playing ', game, after: '' };
      case 'FINISHED_GAME':
        return { before: 'finished ', game, after: ' 🎉' };
      case 'ACHIEVEMENT_UNLOCKED':
        return a.detail
          ? { before: `unlocked “${a.detail}” in `, game, after: '' }
          : { before: `unlocked ${count} ${count === 1 ? 'achievement' : 'achievements'} in `, game, after: '' };
      case 'GOAL_COMPLETED':
        return { before: `completed a goal: ${a.detail ?? ''}`, game: null, after: ' ✨' };
      case 'LIBRARY_SYNCED':
        return { before: `imported ${count} ${count === 1 ? 'game' : 'games'} from Steam`, game: null, after: '' };
    }
  }

  icon(a: Activity): string {
    switch (a.type) {
      case 'GAME_ADDED': return '＋';
      case 'STARTED_PLAYING': return '▶';
      case 'FINISHED_GAME': return '✓';
      case 'ACHIEVEMENT_UNLOCKED': return '🏆';
      case 'GOAL_COMPLETED': return '★';
      case 'LIBRARY_SYNCED': return '⟳';
    }
  }

  // "just now", "5m ago", "3h ago", "2d ago", then a date.
  timeAgo(iso: string): string {
    const seconds = Math.max(0, (Date.now() - new Date(iso).getTime()) / 1000);
    if (seconds < 60) return 'just now';
    if (seconds < 3600) return `${Math.floor(seconds / 60)}m ago`;
    if (seconds < 86400) return `${Math.floor(seconds / 3600)}h ago`;
    if (seconds < 7 * 86400) return `${Math.floor(seconds / 86400)}d ago`;
    return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
  }

  trackById(_: number, a: Activity): number {
    return a.id;
  }
}
