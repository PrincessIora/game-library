package com.backend.dto;

import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CollectionSearchRequest(
        @Size(max = 100, message = "Search must be 100 characters or fewer")
        String search,

        @Size(max = 50, message = "Platform must be 50 characters or fewer")
        String platform,

        @Size(max = 50, message = "Genre must be 50 characters or fewer")
        String genre,

        OwnershipStatus ownershipStatus,

        PlayStatus playStatus,

        @Pattern(regexp = "title|releaseDate",
                message = "Sort must be 'title' or 'releaseDate'")
        String sort,

        @Pattern(regexp = "(?i)asc|desc",
                message = "Direction must be 'asc' or 'desc'")
        String direction
) {}
