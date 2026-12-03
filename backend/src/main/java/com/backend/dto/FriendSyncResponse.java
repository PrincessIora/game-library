package com.backend.dto;

// Result of syncing the friend list from Steam.
//  total   - friends on Steam now
//  added   - new since the last sync
//  removed - no longer friends on Steam, so dropped from the list
public record FriendSyncResponse(int total, int added, int removed) {}
