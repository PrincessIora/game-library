
package com.backend.dto;

import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import jakarta.validation.constraints.Positive;

public record CollectionRequest(
        @Positive(message = "A valid Steam App ID is required")
        long steamAppId,
        OwnershipStatus ownershipStatus,
        PlayStatus playStatus
) {}
