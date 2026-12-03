package com.backend.service;

import com.backend.entity.Collection;
import com.backend.entity.Genre;

import java.util.List;
import java.util.Map;

/**
 * Rough "hours to beat the main story" estimates.
 *
 * Steam doesn't publish completion times, so the estimate comes from the
 * game's Steam genres: the longest "core" genre wins, and Indie / Casual
 * shorten it. It is deliberately simple; users can override it per game
 * (Collection.customHoursToBeat), and a real data source such as IGDB's
 * time-to-beat endpoint could replace {@link #estimateHours} later.
 */
public final class TimeToBeatEstimator {

    // Typical main-story lengths for Steam's core genres.
    private static final Map<String, Integer> CORE_GENRE_HOURS = Map.of(
            "massively multiplayer", 80,
            "rpg", 40,
            "strategy", 30,
            "simulation", 25,
            "sports", 20,
            "adventure", 15,
            "action", 12,
            "racing", 12
    );

    private static final int INDIE_ONLY_HOURS = 8;
    private static final int CASUAL_ONLY_HOURS = 6;
    private static final double INDIE_FACTOR = 0.6;
    private static final double CASUAL_FACTOR = 0.5;

    private TimeToBeatEstimator() {}

    /** Estimated hours, or null when the genres don't say anything (e.g. not synced yet). */
    public static Integer estimateHours(List<String> genres) {
        if (genres == null || genres.isEmpty()) return null;

        int core = 0;
        boolean indie = false, casual = false;
        for (String genre : genres) {
            String key = genre.trim().toLowerCase();
            core = Math.max(core, CORE_GENRE_HOURS.getOrDefault(key, 0));
            indie |= key.equals("indie");
            casual |= key.equals("casual");
        }

        if (core == 0) {
            if (indie) return INDIE_ONLY_HOURS;
            if (casual) return CASUAL_ONLY_HOURS;
            return null;
        }

        double hours = core;
        if (casual) hours *= CASUAL_FACTOR;
        else if (indie) hours *= INDIE_FACTOR;
        return Math.max(1, (int) Math.round(hours));
    }

    public static Integer estimateHours(Collection entry) {
        return estimateHours(entry.getGame().getGenres().stream().map(Genre::getName).toList());
    }

    /** The user's own figure when set, otherwise the estimate; null = unknown. */
    public static Integer hoursToBeat(Collection entry) {
        return entry.getCustomHoursToBeat() != null
                ? entry.getCustomHoursToBeat()
                : estimateHours(entry);
    }

    /** Hours still left to beat it (never negative); null = unknown. */
    public static Double hoursRemaining(Collection entry) {
        Integer total = hoursToBeat(entry);
        if (total == null) return null;
        double played = entry.getPlaytimeMinutes() == null ? 0 : entry.getPlaytimeMinutes() / 60.0;
        return Math.max(0, total - played);
    }
}
