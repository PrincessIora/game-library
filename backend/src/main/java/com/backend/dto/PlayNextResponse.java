package com.backend.dto;

import java.util.List;

public record PlayNextResponse(
        // null when nothing in the collection matches the filters.
        Suggestion pick,
        // A few other options, in the order they were drawn.
        List<Suggestion> alternatives,
        // How many games matched the filters.
        int candidateCount,
        // True when every match had been excluded already, so the picker
        // started over from the full list.
        boolean cycled
) {
    public record Suggestion(
            CollectionResponse game,
            List<String> reasons,
            // Hours left to beat it given current playtime; null = unknown.
            Double hoursRemaining
    ) {}
}
