package com.backend.dto;

import java.time.Instant;
import java.util.List;

// lastSyncedAt is null until the user first syncs their Steam friends.
public record FriendListResponse(
        boolean steamLinked,
        Instant lastSyncedAt,
        List<SteamFriendDto> friends
) {}
