package com.backend.dto;

// A user found by the "Add friends" search, with how they relate to the
// signed-in user. requestId is set for REQUEST_SENT / REQUEST_RECEIVED so
// the page can cancel or accept without another lookup.
public record UserSearchResultDto(
        int userId,
        String username,
        boolean steamLinked,
        Relationship relationship,
        Integer requestId
) {
    public enum Relationship {
        NONE,
        FRIENDS,
        REQUEST_SENT,
        REQUEST_RECEIVED
    }
}
