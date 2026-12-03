package com.backend.dto;

import java.time.Instant;

// A friend added on this site (an accepted friend request).
//  steamId - null when the friend hasn't linked Steam; library
//            comparison needs both users to have linked Steam
public record SiteFriendDto(
        int userId,
        String username,
        String steamId,
        Instant friendsSince
) {}
