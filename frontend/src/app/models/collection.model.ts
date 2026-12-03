
export type OwnershipStatus = 'OWNED' | 'WANTED' | 'BORROWED';

export type PlayStatus =
  | 'PLAYED'
  | 'PLAYING'
  | 'NOT_YET_PLAYED';

export type CollectionSortField = 'title' | 'releaseDate';

export type SortDirection = 'asc' | 'desc';

export interface CollectionEntry {
  id: number;
  gameId: number;
  steamAppId: number;
  gameName: string;
  artworkUrl: string;
  releaseDate: string | null;
  genres: string[];
  platforms: string[];
  ownershipStatus: OwnershipStatus;
  playStatus: PlayStatus;
  /** Steam playtime in minutes; null = not synced from Steam. */
  playtimeMinutes: number | null;
  /** Genre-based estimate; null = unknown. */
  estimatedHoursToBeat: number | null;
  /** The user's own figure; null = not set. */
  customHoursToBeat: number | null;
  /** Whichever of the two applies. */
  hoursToBeat: number | null;
}

export interface CollectionRequest {
  steamAppId: number;
  ownershipStatus: OwnershipStatus;
  playStatus: PlayStatus;
}

export interface CollectionUpdateRequest {
  ownershipStatus?: OwnershipStatus;
  playStatus?: PlayStatus;
}

export interface CollectionQuery {
  search?: string;
  platform?: string;
  genre?: string;
  ownershipStatus?: OwnershipStatus;
  playStatus?: PlayStatus;
  sort?: CollectionSortField;
  direction?: SortDirection;
}

export interface CollectionFilterOptions {
  genres: string[];
  platforms: string[];
}

export interface ApiError {
  status: number;
  message: string;
  fieldErrors?: Record<string, string>;
}
