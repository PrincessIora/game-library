package com.backend.dto;

import java.util.List;

public record ActivityFeedResponse(
        List<ActivityDto> items,
        // Pass as ?before= to load the next (older) page; null = no more.
        Integer nextBeforeId,
        // Accepted site friends whose activity is included.
        int friendCount
) {}
