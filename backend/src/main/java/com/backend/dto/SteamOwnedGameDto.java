package com.backend.dto;

// One entry from IPlayerService/GetOwnedGames. Playtimes are in minutes.
public record SteamOwnedGameDto(
        long appId,
        String name,
        int playtimeForever,
        int playtimeTwoWeeks
) {}
