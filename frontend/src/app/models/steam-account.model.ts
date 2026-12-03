// Mirrors backend com.backend.dto.SteamPlayerSummaryDto
export interface SteamAccount {
  steamId: string;
  personaName: string;
  avatarUrl: string;
  profileUrl: string;
  publicProfile: boolean;
}

// Mirrors backend com.backend.dto.SteamSyncResponse
export interface SteamSyncResult {
  ownedOnSteam: number;
  added: number;
  updated: number;
  unchanged: number;
  detailsPending: number;
  achievementImportsQueued: number;
}

// Mirrors backend com.backend.dto.SteamSyncStatusResponse
export interface SteamSyncStatus {
  pending: number;
  inProgress: boolean;
  achievementImportsPending: number;
  // Steam refused several owned games in a row: "Game details" are probably private.
  achievementsPrivate: boolean;
}

// Mirrors backend com.backend.dto.SteamAchievementImportResponse
export interface SteamAchievementImport {
  // false: Steam won't share unlocks (game not owned, or Game details private)
  available: boolean;
  unlockedOnSteam: number;
  imported: number;
  totalAchievements: number;
}

// Mirrors backend com.backend.dto.SteamGameStatsResponse
export interface SteamGameStats {
  available: boolean;
  stats: { name: string; displayName: string; value: number }[];
}
