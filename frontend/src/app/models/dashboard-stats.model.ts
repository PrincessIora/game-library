import { PlayStatus } from './collection.model';

// Mirrors backend com.backend.dto.DashboardStatsResponse
export interface DashboardStats {
  collection: CollectionStats;
  achievements: AchievementStats;
  games: GameProgress[];
  recentAchievements: RecentAchievement[];
  // Completed achievements with the lowest global unlock rate, rarest first.
  rarestAchievements: RecentAchievement[];
  topGenres: NameCount[];
  // Games still waiting on Steam details; totals are incomplete while > 0.
  pendingGames: number;
}

export interface CollectionStats {
  total: number;
  played: number;
  playing: number;
  notYetPlayed: number;
  owned: number;
  wanted: number;
  borrowed: number;
}

export interface AchievementStats {
  total: number;
  completed: number;
  completionPercent: number;
  gamesWithAchievements: number;
  gamesStarted: number;
  perfectGames: number;
  completedLast30Days: number;
}

export interface GameProgress {
  steamAppId: number;
  title: string;
  coverUrl: string;
  playStatus: PlayStatus | null;
  totalAchievements: number;
  completedAchievements: number;
  completionPercent: number;
}

export interface RecentAchievement {
  name: string;
  iconUrl: string;
  gameTitle: string;
  steamAppId: number;
  completedAt: string;
  // Share of all Steam players who have it; null = unknown.
  globalPercent: number | null;
}

export interface NameCount {
  name: string;
  count: number;
}
