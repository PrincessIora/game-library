package com.backend.entity.enums;

public enum ActivityType {
    // Added a single game to their collection (detail = ownership status).
    GAME_ADDED,
    // Play status changed to PLAYING.
    STARTED_PLAYING,
    // Play status changed to PLAYED.
    FINISHED_GAME,
    // Marked an achievement complete by hand (detail = achievement name),
    // or newly unlocked ones arrived from Steam (itemCount = how many).
    ACHIEVEMENT_UNLOCKED,
    // A completion goal was reached (detail = goal description).
    GOAL_COMPLETED,
    // Imported games from a Steam library sync (itemCount = games added).
    LIBRARY_SYNCED
}
