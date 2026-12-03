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

// Mirrors backend com.backend.dto.SiteFriendDto: a friend added on this site.
export interface SiteFriend {
  userId: number;
  username: string;
  // null when they haven't linked Steam (library comparison needs it)
  steamId: string | null;
  friendsSince: string | null;
}

// Mirrors backend com.backend.dto.FriendListResponse
export interface FriendList {
  steamLinked: boolean;
  lastSyncedAt: string | null;
  friends: SteamFriend[];
  siteFriends: SiteFriend[];
}

export type Relationship = 'NONE' | 'FRIENDS' | 'REQUEST_SENT' | 'REQUEST_RECEIVED';

// Mirrors backend com.backend.dto.UserSearchResultDto
export interface UserSearchResult {
  userId: number;
  username: string;
  steamLinked: boolean;
  relationship: Relationship;
  // set for REQUEST_SENT / REQUEST_RECEIVED
  requestId: number | null;
}

// Mirrors backend com.backend.dto.FriendRequestDto.
// userId/username are the other person (sender if incoming, recipient if outgoing).
export interface FriendRequest {
  id: number;
  userId: number;
  username: string;
  sentAt: string;
}

// Mirrors backend com.backend.dto.FriendRequestsResponse
export interface FriendRequests {
  incoming: FriendRequest[];
  outgoing: FriendRequest[];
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
