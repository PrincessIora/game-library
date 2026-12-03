package com.backend.dto;

// pending:                  collection games still missing store details or achievements
// inProgress:               whether the background worker still has work for this user.
//                           pending > 0 with inProgress false means Steam failed for
//                           those; they're retried on the next sync or dashboard load.
// achievementImportsPending: played games whose Steam unlocks are still to be imported
// achievementsPrivate:      Steam refused several owned games in a row, so the account's
//                           "Game details" are probably private; imports were stopped.
public record SteamSyncStatusResponse(
        int pending,
        boolean inProgress,
        int achievementImportsPending,
        boolean achievementsPrivate
) {}
