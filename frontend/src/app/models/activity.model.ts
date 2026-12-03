export type ActivityType =
  | 'GAME_ADDED'
  | 'STARTED_PLAYING'
  | 'FINISHED_GAME'
  | 'ACHIEVEMENT_UNLOCKED'
  | 'GOAL_COMPLETED'
  | 'LIBRARY_SYNCED';

export interface Activity {
  id: number;
  username: string;
  /** True for the signed-in user's own events. */
  mine: boolean;
  type: ActivityType;
  steamAppId: number | null;
  gameTitle: string | null;
  coverUrl: string | null;
  detail: string | null;
  iconUrl: string | null;
  itemCount: number | null;
  createdAt: string;
}

export interface ActivityFeed {
  items: Activity[];
  /** Pass back as `before` to load older items; null = no more. */
  nextBeforeId: number | null;
  friendCount: number;
}
