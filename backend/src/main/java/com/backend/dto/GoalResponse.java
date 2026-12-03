package com.backend.dto;

import com.backend.entity.enums.GoalType;

import java.time.Instant;
import java.time.LocalDate;

public record GoalResponse(
        int id,
        GoalType type,
        // Human-readable, e.g. "Finish Hades".
        String description,
        // Game fields are null for goals that aren't about one game.
        Long steamAppId,
        String gameTitle,
        String coverUrl,
        int target,
        // Progress towards target, in the target's units.
        long current,
        // 0-100, for a progress bar.
        double percent,
        // e.g. "12 / 40 achievements".
        String progressLabel,
        Status status,
        LocalDate deadline,
        // Days until the deadline (negative = overdue); null = no deadline.
        Long daysLeft,
        Instant createdAt,
        Instant completedAt
) {
    public enum Status { ACTIVE, OVERDUE, COMPLETED }
}
