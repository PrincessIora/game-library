package com.backend.dto;

import java.time.Instant;

// One entry from ISteamUserStats/GetPlayerAchievements. unlockTime is null
// when the achievement isn't unlocked (or Steam has no time for it).
public record SteamPlayerAchievementDto(
        String apiName,
        boolean achieved,
        Instant unlockTime
) {}
