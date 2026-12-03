package com.backend.dto;

import java.util.List;

// Side-by-side comparison of the signed-in user's Steam library with a
// friend's. A library is unavailable when that account's "Game details"
// privacy setting hides it; the game lists are then empty.
// Playtimes are in minutes.
public record FriendComparisonResponse(
        SteamFriendDto friend,
        LibrarySummary me,
        LibrarySummary them,
        List<ComparedGame> shared,
        List<ComparedGame> onlyMine,
        List<ComparedGame> onlyTheirs
) {
    public record LibrarySummary(
            boolean available,
            int gameCount,
            int playedCount,
            long totalPlaytime,
            long recentPlaytime
    ) {
        public static LibrarySummary unavailable() {
            return new LibrarySummary(false, 0, 0, 0, 0);
        }
    }

    // myPlaytime / theirPlaytime are null when that side doesn't own the game.
    public record ComparedGame(
            long appId,
            String name,
            String coverUrl,
            Integer myPlaytime,
            Integer theirPlaytime,
            Integer myRecentPlaytime,
            Integer theirRecentPlaytime,
            boolean inMyCollection
    ) {}
}
