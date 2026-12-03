package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// apiName is the Steam achievement identifier (AchievementDto.apiName).
public record UserAchievementRequest(
        @NotBlank(message = "apiName is required") String apiName,
        @NotNull(message = "completed is required") Boolean completed
) {}
