package com.backend.dto;

import java.time.Instant;
import java.util.List;

// Both players' achievement unlocks for one game. myAvailable /
// theirAvailable are false when Steam won't share that player's unlocks
// (game not owned, or "Game details" not Public).
public record FriendAchievementComparisonResponse(
        long appId,
        boolean myAvailable,
        boolean theirAvailable,
        int total,
        int myUnlocked,
        int theirUnlocked,
        int bothUnlocked,
        List<Row> achievements
) {
    // Unlock times are null when that player hasn't unlocked it.
    public record Row(
            String apiName,
            String displayName,
            String description,
            String iconUrl,
            String iconGrayUrl,
            boolean hidden,
            Double globalPercent,
            boolean mine,
            Instant myUnlockedAt,
            boolean theirs,
            Instant theirUnlockedAt
    ) {}
}
