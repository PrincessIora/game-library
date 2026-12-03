package com.backend.dto;

import java.util.List;

public record FriendRequestsResponse(
        List<FriendRequestDto> incoming,
        List<FriendRequestDto> outgoing
) {}
