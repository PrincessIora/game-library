package com.backend.dto;

import com.backend.entity.SteamFriend;

import java.time.Instant;

// A friend as shown on the friends page.
//  publicProfile - the friend's Steam profile is public; private profiles
//                  usually hide their games, so comparing won't work
//  onPixelGarden - the friend has linked this Steam account to a user here
public record SteamFriendDto(
        String steamId,
        String personaName,
        String avatarUrl,
        String profileUrl,
        boolean publicProfile,
        Instant friendSince,
        boolean onPixelGarden
) {
    public static SteamFriendDto from(SteamFriend f, boolean onPixelGarden) {
        return new SteamFriendDto(
                f.getSteamId(),
                f.getPersonaName(),
                f.getAvatarUrl(),
                f.getProfileUrl(),
                f.isPublicProfile(),
                f.getFriendSince(),
                onPixelGarden);
    }
}
