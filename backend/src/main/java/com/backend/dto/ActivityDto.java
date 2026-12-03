package com.backend.dto;

import com.backend.entity.enums.ActivityType;

import java.time.Instant;

// Game fields are null for events that aren't about one game.
public record ActivityDto(
        int id,
        String username,
        boolean mine,
        ActivityType type,
        Long steamAppId,
        String gameTitle,
        String coverUrl,
        String detail,
        String iconUrl,
        Integer itemCount,
        Instant createdAt
) {}
