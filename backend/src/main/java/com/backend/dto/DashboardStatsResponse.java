package com.backend.dto;

import com.backend.entity.enums.PlayStatus;

import java.time.LocalDateTime;
import java.util.List;

public record DashboardStatsResponse(
        CollectionStats collection,
        AchievementStats achievements,
        List<GameProgress> games,
        List<RecentAchievement> recentAchievements,
        // Completed achievements with the lowest global unlock rate, rarest first.
        List<RecentAchievement> rarestAchievements,
        List<NameCount> topGenres,
        // Collection games still waiting on Steam details / achievement lists;
        // achievement totals and genres are incomplete while this is > 0.
        int pendingGames
) {

    public record CollectionStats(
            long total,
            long played,
            long playing,
            long notYetPlayed,
            long owned,
            long wanted,
            long borrowed
    ) {}

    // Totals cover every game in the collection plus any other game the
    // user has completed achievements in.
    public record AchievementStats(
            long total,
            long completed,
            double completionPercent,
            long gamesWithAchievements,
            long gamesStarted,
            long perfectGames,
            long completedLast30Days
    ) {}

    // playStatus is null for games that aren't in the user's collection.
    public record GameProgress(
            long steamAppId,
            String title,
            String coverUrl,
            PlayStatus playStatus,
            long totalAchievements,
            long completedAchievements,
            double completionPercent
    ) {}

    public record RecentAchievement(
            String name,
            String iconUrl,
            String gameTitle,
            long steamAppId,
            LocalDateTime completedAt,
            // Share of all Steam players who have it; null = unknown.
            Double globalPercent
    ) {}

    public record NameCount(String name, long count) {}
}
