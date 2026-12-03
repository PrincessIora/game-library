package com.backend.dto;

import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;

public record CollectionUpdateRequest(
        OwnershipStatus ownershipStatus,
        PlayStatus playStatus
) {
    @JsonIgnore
    @AssertTrue(message = "Provide an ownershipStatus or a playStatus to update")
    public boolean isAnyFieldPresent() {
        return ownershipStatus != null || playStatus != null;
    }
}
