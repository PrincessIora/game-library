package com.backend.dto;

import java.time.LocalDateTime;

// fromSteam: imported from the user's Steam unlocks (completedAt is then
// Steam's unlock time) rather than marked by hand.
public record UserAchievementResponse(
        String apiName,
        boolean completed,
        LocalDateTime completedAt,
        boolean fromSteam
) {}
