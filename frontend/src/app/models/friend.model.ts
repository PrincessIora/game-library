// Mirrors backend com.backend.dto.SteamFriendDto
export interface SteamFriend {
  steamId: string;
  personaName: string;
  avatarUrl: string;
  profileUrl: string;
  // Private profiles usually hide their games, so comparing won't work.
  publicProfile: boolean;
  friendSince: string | null;
  // The friend has linked this Steam account to a user here.
  onPixelGarden: boolean;
}

// Mirrors backend com.backend.dto.FriendListResponse
export interface FriendList {
  steamLinked: boolean;
  lastSyncedAt: string | null;
  friends: SteamFriend[];
}

// Mirrors backend com.backend.dto.FriendSyncResponse
export interface FriendSyncResult {
  total: number;
  added: number;
  removed: number;
}

// Playtimes are in minutes.
export interface LibrarySummary {
  available: boolean;
  gameCount: number;
  playedCount: number;
  totalPlaytime: number;
  recentPlaytime: number;
}

export interface ComparedGame {
  appId: number;
  name: string;
  coverUrl: string;
  // null when that side doesn't own the game
  myPlaytime: number | null;
  theirPlaytime: number | null;
  myRecentPlaytime: number | null;
  theirRecentPlaytime: number | null;
  inMyCollection: boolean;
}

// Mirrors backend com.backend.dto.FriendComparisonResponse
export interface FriendComparison {
  friend: SteamFriend;
  me: LibrarySummary;
  them: LibrarySummary;
  shared: ComparedGame[];
  onlyMine: ComparedGame[];
  onlyTheirs: ComparedGame[];
}

export interface AchievementComparisonRow {
  apiName: string;
  displayName: string;
  description: string;
  iconUrl: string;
  iconGrayUrl: string;
  hidden: boolean;
  globalPercent: number | null;
  mine: boolean;
  myUnlockedAt: string | null;
  theirs: boolean;
  theirUnlockedAt: string | null;
}

// Mirrors backend com.backend.dto.FriendAchievementComparisonResponse
export interface AchievementComparison {
  appId: number;
  myAvailable: boolean;
  theirAvailable: boolean;
  total: number;
  myUnlocked: number;
  theirUnlocked: number;
  bothUnlocked: number;
  achievements: AchievementComparisonRow[];
}
