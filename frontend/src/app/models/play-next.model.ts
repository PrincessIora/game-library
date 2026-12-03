import { CollectionEntry } from './collection.model';

export interface PlayNextSuggestion {
  game: CollectionEntry;
  reasons: string[];
  /** Hours left to beat it given current playtime; null = unknown. */
  hoursRemaining: number | null;
}

export interface PlayNextResponse {
  /** null when nothing matches the filters. */
  pick: PlayNextSuggestion | null;
  alternatives: PlayNextSuggestion[];
  candidateCount: number;
  /** Every match had been shown already, so the picker started over. */
  cycled: boolean;
}

export interface PlayNextQuery {
  maxHours?: number | null;
  genre?: string;
  includeStarted?: boolean;
  includeWishlist?: boolean;
  exclude?: number[];
}
