package com.backend.dto;

import com.backend.entity.enums.GoalType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

// steamAppId is required for FINISH_GAME / GAME_ACHIEVEMENTS (checked in
// GoalService). target is ignored for FINISH_GAME, a percentage (1-100) for
// GAME_ACHIEVEMENTS, and a count otherwise.
public record GoalRequest(
        @NotNull(message = "Choose a goal type")
        GoalType type,
        Long steamAppId,
        @Min(value = 1, message = "Target must be at least 1")
        @Max(value = 1000, message = "Target must be 1000 or less")
        Integer target,
        LocalDate deadline
) {}
