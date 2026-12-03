package com.backend.service;

import com.backend.dto.SteamOwnedGameDto;
import com.backend.dto.SteamPlayerSummaryDto;
import com.backend.dto.SteamSyncResponse;
import com.backend.dto.SteamSyncStatusResponse;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GameRepository;
import com.backend.repository.SteamFriendRepository;
import com.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SteamAccountService {

    private static final Logger log = LoggerFactory.getLogger(SteamAccountService.class);

    static final String NOT_FOUND_MESSAGE =
            "We couldn't find that Steam profile. Paste your profile link "
                    + "(steamcommunity.com/id/... or /profiles/...) or your 17-digit Steam ID.";

    static final String PRIVATE_LIBRARY_MESSAGE =
            "Steam won't share this account's games. In Steam, open Profile → Edit Profile → "
                    + "Privacy Settings and set \"Game details\" to Public, then sync again.";

    private final SteamService steamService;
    private final SteamEnrichmentService enrichmentService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final CollectionRepository collectionRepository;
    private final GameRepository gameRepository;
    private final SteamFriendRepository friendRepository;
    private final ActivityService activityService;

    public SteamAccountService(
            SteamService steamService,
            SteamEnrichmentService enrichmentService,
            UserService userService,
            UserRepository userRepository,
            CollectionRepository collectionRepository,
            GameRepository gameRepository,
            SteamFriendRepository friendRepository,
            ActivityService activityService) {
        this.steamService = steamService;
        this.enrichmentService = enrichmentService;
        this.userService = userService;
        this.userRepository = userRepository;
        this.collectionRepository = collectionRepository;
        this.gameRepository = gameRepository;
        this.friendRepository = friendRepository;
        this.activityService = activityService;
    }

    /** Empty if no Steam account is linked. */
    @Transactional(readOnly = true)
    public Optional<SteamPlayerSummaryDto> getAccount(String username) {
        String steamId = requireUser(username).getSteamId();
        if (steamId == null) {
            return Optional.empty();
        }

        // Still show the link if Steam is unreachable, just without the profile.
        try {
            return Optional.of(steamService.getPlayerSummary(steamId)
                    .orElseGet(() -> bareSummary(steamId)));
        } catch (RuntimeException e) {
            log.warn("Could not load Steam profile {}: {}", steamId, e.getMessage());
            return Optional.of(bareSummary(steamId));
        }
    }

    @Transactional
    public SteamPlayerSummaryDto link(String username, String profile) {
        User user = requireUser(username);

        String steamId = steamService.resolveSteamId(profile)
                .orElseThrow(() -> new IllegalArgumentException(NOT_FOUND_MESSAGE));

        SteamPlayerSummaryDto summary = steamService.getPlayerSummary(steamId)
                .orElseThrow(() -> new IllegalArgumentException(NOT_FOUND_MESSAGE));

        // Friends synced for a different Steam account no longer apply.
        if (!steamId.equals(user.getSteamId())) {
            friendRepository.deleteByUser_Id(user.getId());
        }
        user.setSteamId(steamId);
        userRepository.save(user);
        return summary;
    }

    /** Collection entries added by earlier syncs are kept; synced friends are not. */
    @Transactional
    public void unlink(String username) {
        User user = requireUser(username);
        friendRepository.deleteByUser_Id(user.getId());
        user.setSteamId(null);
        userRepository.save(user);
    }

    /**
     * Adds every game the linked Steam account owns to the collection.
     *  - New games: OWNED, play status from playtime (played in the last two
     *    weeks = PLAYING, any playtime = PLAYED, none = NOT_YET_PLAYED).
     *  - Games already in the collection: ownership becomes OWNED; play status
     *    only moves forward from NOT_YET_PLAYED, so a status the user chose
     *    themselves is never overwritten.
     *  - Games in the collection but not on Steam are left alone.
     * Games new to the database get only a title and artwork here; the
     * background worker fills in the rest.
     */
    @Transactional
    public SteamSyncResponse sync(String username) {
        User user = requireUser(username);
        if (user.getSteamId() == null) {
            throw new IllegalArgumentException("Connect your Steam account first.");
        }

        // De-duplicate by app ID, just in case Steam repeats one.
        Map<Long, SteamOwnedGameDto> owned = steamService.getOwnedGames(user.getSteamId())
                .orElseThrow(() -> new IllegalArgumentException(PRIVATE_LIBRARY_MESSAGE))
                .stream()
                .collect(Collectors.toMap(SteamOwnedGameDto::appId, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));

        Map<Long, Collection> entriesByApp = collectionRepository.findAllByUser_Id(user.getId())
                .stream()
                .collect(Collectors.toMap(c -> c.getGame().getExternalGameId(), Function.identity()));

        Map<Long, Game> gamesByApp = new HashMap<>();
        if (!owned.isEmpty()) {
            gameRepository.findByExternalGameIdIn(owned.keySet())
                    .forEach(g -> gamesByApp.put(g.getExternalGameId(), g));
        }

        // Create games the database hasn't seen yet (title + artwork only).
        List<Game> newGames = owned.values().stream()
                .filter(o -> !gamesByApp.containsKey(o.appId()))
                .map(this::libraryGame)
                .toList();
        gameRepository.saveAll(newGames).forEach(g -> gamesByApp.put(g.getExternalGameId(), g));

        int added = 0, updated = 0, unchanged = 0;
        List<Collection> toSave = new ArrayList<>();

        for (SteamOwnedGameDto o : owned.values()) {
            PlayStatus fromPlaytime = playStatusFor(o);
            Collection entry = entriesByApp.get(o.appId());

            if (entry == null) {
                Collection created = new Collection(user, gamesByApp.get(o.appId()));
                created.setOwnershipStatus(OwnershipStatus.OWNED);
                created.setPlayStatus(fromPlaytime);
                created.setPlaytimeMinutes(o.playtimeForever());
                toSave.add(created);
                added++;
                continue;
            }

            boolean changed = false;
            if (entry.getOwnershipStatus() != OwnershipStatus.OWNED) {
                entry.setOwnershipStatus(OwnershipStatus.OWNED);
                changed = true;
            }
            if (entry.getPlayStatus() == PlayStatus.NOT_YET_PLAYED
                    && fromPlaytime != PlayStatus.NOT_YET_PLAYED) {
                entry.setPlayStatus(fromPlaytime);
                changed = true;
            }

            if (changed) {
                updated++;
            } else {
                unchanged++;
            }

            // Playtime is refreshed every sync but doesn't count as an
            // "update" in the summary the user sees.
            boolean playtimeChanged = !Integer.valueOf(o.playtimeForever()).equals(entry.getPlaytimeMinutes());
            if (playtimeChanged) {
                entry.setPlaytimeMinutes(o.playtimeForever());
            }
            if (changed || playtimeChanged) {
                toSave.add(entry);
            }
        }

        collectionRepository.saveAll(toSave);
        activityService.librarySynced(user, added);

        // Games never played can't have unlocks, so only played ones are imported.
        List<Integer> played = owned.values().stream()
                .filter(o -> o.playtimeForever() > 0)
                .map(o -> gamesByApp.get(o.appId()).getId())
                .toList();

        List<Integer> pending = collectionRepository.findGameIdsNeedingSync(user.getId());
        enqueueAfterCommit(user.getId(), pending, played);

        return new SteamSyncResponse(owned.size(), added, updated, unchanged, pending.size(), played.size());
    }

    @Transactional(readOnly = true)
    public SteamSyncStatusResponse status(String username) {
        int userId = requireUser(username).getId();
        List<Integer> pending = collectionRepository.findGameIdsNeedingSync(userId);
        int imports = enrichmentService.pendingAchievementImports(userId);
        boolean inProgress = imports > 0 || pending.stream().anyMatch(enrichmentService::isQueued);
        return new SteamSyncStatusResponse(
                pending.size(), inProgress, imports, enrichmentService.achievementsLookPrivate(userId));
    }

    private static PlayStatus playStatusFor(SteamOwnedGameDto game) {
        if (game.playtimeTwoWeeks() > 0) return PlayStatus.PLAYING;
        if (game.playtimeForever() > 0) return PlayStatus.PLAYED;
        return PlayStatus.NOT_YET_PLAYED;
    }

    private Game libraryGame(SteamOwnedGameDto owned) {
        Game game = new Game();
        game.setExternalGameId(owned.appId());
        game.setTitle(owned.name());
        game.setCoverUrl(SteamService.headerImageUrl(owned.appId()));
        return game;
    }

    // The worker reads games in its own transaction, so it must not start
    // until the rows this sync created are committed. Details are queued
    // first so each game's achievement list exists before unlocks import.
    private void enqueueAfterCommit(int userId, List<Integer> needDetails, List<Integer> toImport) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enrichmentService.enqueue(needDetails);
                enrichmentService.enqueueAchievementImports(userId, toImport);
            }
        });
    }

    private static SteamPlayerSummaryDto bareSummary(String steamId) {
        return new SteamPlayerSummaryDto(steamId, "", "", "https://steamcommunity.com/profiles/" + steamId, false);
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        return user;
    }
}
