package com.backend.dto;

import java.time.Instant;

// A pending friend request. userId/username are the *other* user:
// the sender for an incoming request, the recipient for an outgoing one.
public record FriendRequestDto(
        int id,
        int userId,
        String username,
        Instant sentAt
) {}
