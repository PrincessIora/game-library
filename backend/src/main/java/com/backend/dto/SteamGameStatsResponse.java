package com.backend.dto;

import java.util.List;

// The signed-in user's stats for one game (ISteamUserStats/GetUserStatsForGame).
// available is false when Steam won't share them: the account doesn't own
// the game, or its "Game details" privacy setting isn't Public.
// Only stats the game gives a display name are included.
public record SteamGameStatsResponse(
        boolean available,
        List<Stat> stats
) {
    public record Stat(String name, String displayName, double value) {}

    public static SteamGameStatsResponse unavailable() {
        return new SteamGameStatsResponse(false, List.of());
    }
}
