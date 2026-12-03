package com.backend.dto;

// globalPercent: share of all Steam players who have unlocked it, or null
// when Steam doesn't publish percentages for the game.
public record AchievementDto(
        String apiName,
        String name,
        String description,
        String iconUrl,
        String iconGrayUrl,
        boolean hidden,
        Double globalPercent
) {
    public AchievementDto(
            String apiName,
            String name,
            String description,
            String iconUrl,
            String iconGrayUrl,
            boolean hidden) {
        this(apiName, name, description, iconUrl, iconGrayUrl, hidden, null);
    }

    public AchievementDto withGlobalPercent(Double percent) {
        return new AchievementDto(apiName, name, description, iconUrl, iconGrayUrl, hidden, percent);
    }
}
