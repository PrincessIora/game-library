package com.backend.service;

import com.backend.dto.AchievementDto;
import com.backend.dto.FriendAchievementComparisonResponse;
import com.backend.dto.FriendComparisonResponse;
import com.backend.dto.FriendComparisonResponse.ComparedGame;
import com.backend.dto.FriendComparisonResponse.LibrarySummary;
import com.backend.dto.FriendListResponse;
import com.backend.dto.FriendSyncResponse;
import com.backend.dto.SiteFriendDto;
import com.backend.dto.SteamFriendDto;
import com.backend.dto.SteamFriendLinkDto;
import com.backend.dto.SteamOwnedGameDto;
import com.backend.dto.SteamPlayerAchievementDto;
import com.backend.dto.SteamPlayerSummaryDto;
import com.backend.entity.SteamFriend;
import com.backend.entity.User;
import com.backend.repository.CollectionRepository;
import com.backend.repository.SteamFriendRepository;
import com.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The signed-in user's Steam friends: syncing the list from Steam and
 * comparing libraries and achievements with one friend.
 *
 * Steam calls are made outside any DB transaction; only the reads and
 * writes around them run in one, so a slow Steam response never holds a
 * transaction open.
 */
@Service
public class SteamFriendService {

    private static final Logger log = LoggerFactory.getLogger(SteamFriendService.class);

    static final String PRIVATE_FRIENDS_MESSAGE =
            "Steam won't share your friends list. In Steam, open Profile → Edit Profile → "
                    + "Privacy Settings and set \"Friends List\" to Public, then sync again.";

    static final String NOT_A_FRIEND_MESSAGE =
            "That account isn't in your friends list. Sync your Steam friends and try again.";

    private final SteamService steamService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final SteamFriendRepository friendRepository;
    private final CollectionRepository collectionRepository;
    private final FriendRequestService friendRequestService;
    private final TransactionTemplate tx;

    public SteamFriendService(
            SteamService steamService,
            UserService userService,
            UserRepository userRepository,
            SteamFriendRepository friendRepository,
            CollectionRepository collectionRepository,
            FriendRequestService friendRequestService,
            PlatformTransactionManager transactionManager) {
        this.friendRequestService = friendRequestService;
        this.steamService = steamService;
        this.userService = userService;
        this.userRepository = userRepository;
        this.friendRepository = friendRepository;
        this.collectionRepository = collectionRepository;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** The friends saved by the last sync, alphabetically. Never calls Steam. */
    public FriendListResponse list(String username) {
        User user = requireUser(username);
        return tx.execute(status -> {
            List<SteamFriend> friends = friendRepository.findByUser_Id(user.getId());
            Set<String> onSite = steamIdsOnSite(friends);

            List<SteamFriendDto> dtos = friends.stream()
                    .sorted(Comparator.comparing(
                            (SteamFriend f) -> Objects.requireNonNullElse(f.getPersonaName(), ""),
                            String.CASE_INSENSITIVE_ORDER))
                    .map(f -> SteamFriendDto.from(f, onSite.contains(f.getSteamId())))
                    .toList();

            return new FriendListResponse(
                    user.getSteamId() != null,
                    friendRepository.findLastSyncedAt(user.getId()).orElse(null),
                    dtos,
                    friendRequestService.listFriends(user.getId()));
        });
    }

    /**
     * Replaces the saved friend list with the one on Steam: new friends are
     * added, existing ones get fresh profile details, and anyone no longer
     * a friend on Steam is removed.
     */
    public FriendSyncResponse sync(String username) {
        User user = requireLinkedUser(username);

        List<SteamFriendLinkDto> links = steamService.getFriendList(user.getSteamId())
                .orElseThrow(() -> new IllegalArgumentException(PRIVATE_FRIENDS_MESSAGE));

        // De-duplicate by Steam ID, just in case Steam repeats one.
        Map<String, SteamFriendLinkDto> bySteamId = links.stream()
                .collect(Collectors.toMap(SteamFriendLinkDto::steamId, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new));

        Map<String, SteamPlayerSummaryDto> summaries = bySteamId.isEmpty()
                ? Map.of()
                : steamService.getPlayerSummaries(bySteamId.keySet());

        Instant now = Instant.now();

        return tx.execute(status -> {
            Map<String, SteamFriend> existing = friendRepository.findByUser_Id(user.getId()).stream()
                    .collect(Collectors.toMap(SteamFriend::getSteamId, Function.identity(), (a, b) -> a));

            List<SteamFriend> removed = existing.values().stream()
                    .filter(f -> !bySteamId.containsKey(f.getSteamId()))
                    .toList();
            friendRepository.deleteAll(removed);

            int added = 0;
            List<SteamFriend> toSave = new ArrayList<>();
            User owner = userRepository.getReferenceById(user.getId());

            for (SteamFriendLinkDto link : bySteamId.values()) {
                SteamFriend friend = existing.get(link.steamId());
                if (friend == null) {
                    friend = new SteamFriend(owner, link.steamId());
                    added++;
                }

                SteamPlayerSummaryDto summary = summaries.get(link.steamId());
                if (summary != null) {
                    friend.setPersonaName(summary.personaName());
                    friend.setAvatarUrl(summary.avatarUrl());
                    friend.setProfileUrl(summary.profileUrl());
                    friend.setPublicProfile(summary.publicProfile());
                } else if (friend.getProfileUrl() == null) {
                    friend.setProfileUrl("https://steamcommunity.com/profiles/" + link.steamId());
                }
                friend.setFriendSince(link.friendSince());
                friend.setSyncedAt(now);
                toSave.add(friend);
            }

            friendRepository.saveAll(toSave);
            return new FriendSyncResponse(bySteamId.size(), added, removed.size());
        });
    }

    /**
     * Compares the user's Steam library with a friend's: games both own,
     * games only one of them owns, and playtime totals.
     */
    public FriendComparisonResponse compare(String username, String friendSteamId) {
        User user = requireLinkedUser(username);
        SteamFriendDto friend = requireFriend(user, friendSteamId);

        Optional<Map<Long, SteamOwnedGameDto>> mine = ownedGames(user.getSteamId());
        Optional<Map<Long, SteamOwnedGameDto>> theirs = ownedGames(friendSteamId);

        Set<Long> inCollection = tx.execute(status ->
                new HashSet<>(collectionRepository.findSteamAppIdsByUserId(user.getId())));

        Map<Long, SteamOwnedGameDto> my = mine.orElse(Map.of());
        Map<Long, SteamOwnedGameDto> their = theirs.orElse(Map.of());

        List<ComparedGame> shared = new ArrayList<>();
        List<ComparedGame> onlyMine = new ArrayList<>();
        List<ComparedGame> onlyTheirs = new ArrayList<>();

        for (SteamOwnedGameDto g : my.values()) {
            SteamOwnedGameDto t = their.get(g.appId());
            ComparedGame row = compared(g.appId(), g.name(), g, t, inCollection);
            (t == null ? onlyMine : shared).add(row);
        }
        for (SteamOwnedGameDto t : their.values()) {
            if (!my.containsKey(t.appId())) {
                onlyTheirs.add(compared(t.appId(), t.name(), null, t, inCollection));
            }
        }

        // Shared: most played together first. Others: most played by the owner first.
        shared.sort(Comparator.comparingLong((ComparedGame c) ->
                -((long) c.myPlaytime() + c.theirPlaytime())).thenComparing(ComparedGame::name));
        onlyMine.sort(Comparator.comparingInt((ComparedGame c) -> -c.myPlaytime()).thenComparing(ComparedGame::name));
        onlyTheirs.sort(Comparator.comparingInt((ComparedGame c) -> -c.theirPlaytime()).thenComparing(ComparedGame::name));

        return new FriendComparisonResponse(
                friend,
                summarize(mine),
                summarize(theirs),
                shared,
                onlyMine,
                onlyTheirs);
    }

    /** Both players' unlocks for one game, side by side. */
    public FriendAchievementComparisonResponse compareAchievements(
            String username, String friendSteamId, long appId) {
        if (appId <= 0) {
            throw new IllegalArgumentException("A valid Steam App ID is required");
        }

        User user = requireLinkedUser(username);
        requireFriend(user, friendSteamId);

        List<AchievementDto> schema = achievementSchema(appId);
        Map<String, Double> percentages = globalPercentages(appId);

        Optional<Map<String, SteamPlayerAchievementDto>> mine = unlocks(user.getSteamId(), appId);
        Optional<Map<String, SteamPlayerAchievementDto>> theirs = unlocks(friendSteamId, appId);

        int myCount = 0, theirCount = 0, both = 0;
        List<FriendAchievementComparisonResponse.Row> rows = new ArrayList<>();

        for (AchievementDto a : schema) {
            SteamPlayerAchievementDto m = mine.map(u -> u.get(a.apiName())).orElse(null);
            SteamPlayerAchievementDto t = theirs.map(u -> u.get(a.apiName())).orElse(null);
            boolean mineDone = m != null && m.achieved();
            boolean theirsDone = t != null && t.achieved();

            if (mineDone) myCount++;
            if (theirsDone) theirCount++;
            if (mineDone && theirsDone) both++;

            rows.add(new FriendAchievementComparisonResponse.Row(
                    a.apiName(),
                    a.name(),
                    a.description(),
                    a.iconUrl(),
                    a.iconGrayUrl(),
                    a.hidden(),
                    percentages.get(a.apiName()),
                    mineDone,
                    mineDone ? m.unlockTime() : null,
                    theirsDone,
                    theirsDone ? t.unlockTime() : null));
        }

        return new FriendAchievementComparisonResponse(
                appId, mine.isPresent(), theirs.isPresent(),
                schema.size(), myCount, theirCount, both, rows);
    }

    // ---------------------------------------------------------------

    private static ComparedGame compared(
            long appId, String name, SteamOwnedGameDto mine, SteamOwnedGameDto theirs, Set<Long> inCollection) {
        return new ComparedGame(
                appId,
                name,
                SteamService.headerImageUrl(appId),
                mine == null ? null : mine.playtimeForever(),
                theirs == null ? null : theirs.playtimeForever(),
                mine == null ? null : mine.playtimeTwoWeeks(),
                theirs == null ? null : theirs.playtimeTwoWeeks(),
                inCollection.contains(appId));
    }

    private static LibrarySummary summarize(Optional<Map<Long, SteamOwnedGameDto>> library) {
        if (library.isEmpty()) return LibrarySummary.unavailable();

        Collection<SteamOwnedGameDto> games = library.get().values();
        return new LibrarySummary(
                true,
                games.size(),
                (int) games.stream().filter(g -> g.playtimeForever() > 0).count(),
                games.stream().mapToLong(SteamOwnedGameDto::playtimeForever).sum(),
                games.stream().mapToLong(SteamOwnedGameDto::playtimeTwoWeeks).sum());
    }

    // Empty when the account's "Game details" are private.
    private Optional<Map<Long, SteamOwnedGameDto>> ownedGames(String steamId) {
        return steamService.getOwnedGames(steamId).map(games -> games.stream()
                .collect(Collectors.toMap(SteamOwnedGameDto::appId, Function.identity(),
                        (a, b) -> a, LinkedHashMap::new)));
    }

    private Optional<Map<String, SteamPlayerAchievementDto>> unlocks(String steamId, long appId) {
        return steamService.getPlayerAchievements(steamId, appId).map(list -> list.stream()
                .collect(Collectors.toMap(SteamPlayerAchievementDto::apiName, Function.identity(), (a, b) -> a)));
    }

    // Steam answers 400/403 for games without achievements; treat that as none.
    private List<AchievementDto> achievementSchema(long appId) {
        try {
            return steamService.getAchievements(appId);
        } catch (SteamService.SteamApiException e) {
            throw e;
        } catch (RuntimeException e) {
            log.info("No achievement schema for app {}: {}", appId, e.getMessage());
            return List.of();
        }
    }

    // Percentages are a nice-to-have; never fail a comparison over them.
    private Map<String, Double> globalPercentages(long appId) {
        try {
            return steamService.getGlobalAchievementPercentages(appId);
        } catch (RuntimeException e) {
            log.warn("Could not fetch global achievement percentages for app {}: {}", appId, e.getMessage());
            return Map.of();
        }
    }

    private Set<String> steamIdsOnSite(List<SteamFriend> friends) {
        if (friends.isEmpty()) return Set.of();
        Set<String> ids = friends.stream().map(SteamFriend::getSteamId).collect(Collectors.toSet());
        return userRepository.findBySteamIdIn(ids).stream()
                .map(User::getSteamId)
                .collect(Collectors.toSet());
    }

    // Comparisons are limited to Steam friends from the user's last sync and
    // friends added on this site who have linked that Steam account.
    private SteamFriendDto requireFriend(User user, String friendSteamId) {
        if (!SteamService.isSteamId(friendSteamId)) {
            throw new IllegalArgumentException(NOT_A_FRIEND_MESSAGE);
        }
        SteamFriendDto steamFriend = tx.execute(status ->
                friendRepository.findByUser_IdAndSteamId(user.getId(), friendSteamId)
                        .map(friend -> SteamFriendDto.from(friend,
                                !userRepository.findBySteamIdIn(List.of(friendSteamId)).isEmpty()))
                        .orElse(null));
        if (steamFriend != null) {
            return steamFriend;
        }

        SiteFriendDto siteFriend = friendRequestService.findFriendBySteamId(user.getId(), friendSteamId)
                .orElseThrow(() -> new IllegalArgumentException(NOT_A_FRIEND_MESSAGE));
        return new SteamFriendDto(
                friendSteamId,
                siteFriend.username(),
                null,
                "https://steamcommunity.com/profiles/" + friendSteamId,
                true,
                siteFriend.friendsSince(),
                true);
    }

    private User requireLinkedUser(String username) {
        User user = requireUser(username);
        if (user.getSteamId() == null) {
            throw new IllegalArgumentException("Connect your Steam account first.");
        }
        return user;
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        return user;
    }
}
