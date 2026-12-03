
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
        PlayStatus playStatus
) {}
