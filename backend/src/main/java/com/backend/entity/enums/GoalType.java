package com.backend.entity.enums;

public enum GoalType {
    // Mark one game as PLAYED. Needs a game; target is always 1.
    FINISH_GAME,
    // Reach target% of one game's achievements. Needs a game; target 1-100.
    GAME_ACHIEVEMENTS,
    // Finish (mark PLAYED) target games after the goal was set.
    FINISH_COUNT,
    // Unlock target achievements in any game after the goal was set.
    ACHIEVEMENT_COUNT;

    public boolean needsGame() {
        return this == FINISH_GAME || this == GAME_ACHIEVEMENTS;
    }
}
