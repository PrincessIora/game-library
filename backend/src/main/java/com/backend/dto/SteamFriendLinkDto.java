package com.backend.dto;

import java.time.Instant;

// One entry from ISteamUser/GetFriendList. friendSince is null when Steam sends 0.
public record SteamFriendLinkDto(String steamId, Instant friendSince) {}
