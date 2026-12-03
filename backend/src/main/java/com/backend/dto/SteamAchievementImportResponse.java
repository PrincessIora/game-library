package com.backend.dto;

// Result of importing a user's Steam unlocks for one game.
//  available        - false when Steam won't share them (game not owned, or
//                     "Game details" privacy isn't Public); counts are 0
//  unlockedOnSteam  - achievements unlocked on Steam
//  imported         - newly marked complete by this import
//  totalAchievements - achievements the game has
public record SteamAchievementImportResponse(
        boolean available,
        int unlockedOnSteam,
        int imported,
        int totalAchievements
) {
    public static SteamAchievementImportResponse unavailable(int total) {
        return new SteamAchievementImportResponse(false, 0, 0, total);
    }
}
