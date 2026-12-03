
package com.backend.dto;

import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;

import java.util.List;

public record CollectionResponse(
        int id,
        int gameId,
        long steamAppId,
        String gameName,
        String artworkUrl,
        String releaseDate,
        List<String> genres,
        List<String> platforms,
        OwnershipStatus ownershipStatus,
        PlayStatus playStatus,
        // Steam playtime in minutes; null = not synced from Steam.
        Integer playtimeMinutes,
        // Genre-based estimate (null = unknown) and the user's own figure
        // (null = not set); hoursToBeat is whichever applies.
        Integer estimatedHoursToBeat,
        Integer customHoursToBeat,
        Integer hoursToBeat
) {}
