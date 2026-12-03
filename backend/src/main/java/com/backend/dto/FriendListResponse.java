package com.backend.dto;

import java.time.Instant;
import java.util.List;

// lastSyncedAt is null until the user first syncs their Steam friends.
//  friends     - Steam friends from the last sync
//  siteFriends - friends added on this site via friend requests
public record FriendListResponse(
        boolean steamLinked,
        Instant lastSyncedAt,
        List<SteamFriendDto> friends,
        List<SiteFriendDto> siteFriends
) {}
