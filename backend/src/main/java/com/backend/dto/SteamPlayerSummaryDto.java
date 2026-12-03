package com.backend.dto;

// From ISteamUser/GetPlayerSummaries. publicProfile is Steam's
// communityvisibilitystate == 3; anything else means private/friends-only.
public record SteamPlayerSummaryDto(
        String steamId,
        String personaName,
        String avatarUrl,
        String profileUrl,
        boolean publicProfile
) {}
