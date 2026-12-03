package com.backend.dto;

// Result of syncing a Steam library into the collection.
//  added                    - new collection entries
//  updated                  - existing entries changed (ownership -> OWNED and/or
//                             play status moved forward from playtime)
//  unchanged                - already in the collection, nothing to change
//  detailsPending           - collection games still waiting on store details /
//                             achievement lists from the background worker
//  achievementImportsQueued - played games whose Steam unlocks are being imported
public record SteamSyncResponse(
        int ownedOnSteam,
        int added,
        int updated,
        int unchanged,
        int detailsPending,
        int achievementImportsQueued
) {}
