package com.backend.service;

import com.backend.dto.DashboardStatsResponse;
import com.backend.dto.DashboardStatsResponse.AchievementStats;
import com.backend.dto.DashboardStatsResponse.CollectionStats;
import com.backend.dto.DashboardStatsResponse.GameProgress;
import com.backend.dto.DashboardStatsResponse.NameCount;
import com.backend.dto.DashboardStatsResponse.RecentAchievement;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.UserAchievement;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.AchievementRepository;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GameRepository;
import com.backend.repository.UserAchievementRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class StatsService {

    private static final int RECENT_LIMIT = 5;
    private static final int RAREST_LIMIT = 3;
    private static final int TOP_GENRES_LIMIT = 5;

    private final CollectionRepository collectionRepository;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final GameRepository gameRepository;
    private final SteamEnrichmentService enrichmentService;
    private final UserService userService;

    public StatsService(
            CollectionRepository collectionRepository,
            AchievementRepository achievementRepository,
            UserAchievementRepository userAchievementRepository,
            GameRepository gameRepository,
            SteamEnrichmentService enrichmentService,
            UserService userService) {
        this.collectionRepository = collectionRepository;
        this.achievementRepository = achievementRepository;
        this.userAchievementRepository = userAchievementRepository;
        this.gameRepository = gameRepository;
        this.enrichmentService = enrichmentService;
        this.userService = userService;
    }

    // Collection games still missing their achievement list (e.g. just
    // synced from a Steam library) are handed to the background worker
    // rather than fetched here, so a big library can't stall the dashboard.
    // Their count is returned so the page can say totals are still filling in.
    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboard(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        int userId = user.getId();

        List<Collection> entries = collectionRepository.findAllByUser_Id(userId);

        List<Integer> pending = collectionRepository.findGameIdsNeedingSync(userId);
        enrichmentService.enqueue(pending);

        AchievementsResult achievements = achievementStatsAndGames(userId, entries);

        return new DashboardStatsResponse(
                collectionStats(userId),
                achievements.stats(),
                achievements.games(),
                toAchievementList(userAchievementRepository
                        .findRecentlyCompleted(userId, PageRequest.of(0, RECENT_LIMIT))),
                toAchievementList(userAchievementRepository
                        .findRarestCompleted(userId, PageRequest.of(0, RAREST_LIMIT))),
                topGenres(userId),
                pending.size());
    }

    private CollectionStats collectionStats(int userId) {
        Map<PlayStatus, Long> play = toCounts(collectionRepository.countByPlayStatus(userId));
        Map<OwnershipStatus, Long> owned = toCounts(collectionRepository.countByOwnershipStatus(userId));

        long total = play.values().stream().mapToLong(Long::longValue).sum();

        return new CollectionStats(
                total,
                play.getOrDefault(PlayStatus.PLAYED, 0L),
                play.getOrDefault(PlayStatus.PLAYING, 0L),
                play.getOrDefault(PlayStatus.NOT_YET_PLAYED, 0L),
                owned.getOrDefault(OwnershipStatus.OWNED, 0L),
                owned.getOrDefault(OwnershipStatus.WANTED, 0L),
                owned.getOrDefault(OwnershipStatus.BORROWED, 0L));
    }

    private AchievementsResult achievementStatsAndGames(int userId, List<Collection> entries) {
        Map<Integer, Long> completedByGame = toCounts(userAchievementRepository.countCompletedByGame(userId));

        Map<Integer, PlayStatus> playStatusByGame = new HashMap<>();
        Set<Integer> gameIds = new HashSet<>(completedByGame.keySet());
        for (Collection entry : entries) {
            gameIds.add(entry.getGame().getId());
            playStatusByGame.put(entry.getGame().getId(), entry.getPlayStatus());
        }

        if (gameIds.isEmpty()) {
            return new AchievementsResult(
                    new AchievementStats(0, 0, 0, 0, 0, 0, 0), List.of());
        }

        Map<Integer, Long> totalByGame = toCounts(achievementRepository.countByGameIds(gameIds));
        Map<Integer, Game> games = gameRepository.findAllById(gameIds).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));

        List<GameProgress> progress = new ArrayList<>();
        long total = 0, completed = 0, started = 0, perfect = 0;

        for (int gameId : gameIds) {
            long gameTotal = totalByGame.getOrDefault(gameId, 0L);
            Game game = games.get(gameId);
            if (gameTotal == 0 || game == null) continue;

            long gameCompleted = Math.min(completedByGame.getOrDefault(gameId, 0L), gameTotal);

            total += gameTotal;
            completed += gameCompleted;
            if (gameCompleted > 0) started++;
            if (gameCompleted == gameTotal) perfect++;

            progress.add(new GameProgress(
                    game.getExternalGameId(),
                    game.getTitle(),
                    game.getCoverUrl(),
                    playStatusByGame.get(gameId),
                    gameTotal,
                    gameCompleted,
                    percent(gameCompleted, gameTotal)));
        }

        progress.sort(Comparator
                .comparingDouble(GameProgress::completionPercent).reversed()
                .thenComparing(GameProgress::title, String.CASE_INSENSITIVE_ORDER));

        long last30Days = userAchievementRepository
                .countByUser_IdAndCompletedTrueAndCompletedAtAfter(
                        userId, LocalDateTime.now().minusDays(30));

        return new AchievementsResult(
                new AchievementStats(
                        total, completed, percent(completed, total),
                        progress.size(), started, perfect, last30Days),
                progress);
    }

    private List<RecentAchievement> toAchievementList(List<UserAchievement> recent) {
        Set<Integer> gameIds = recent.stream()
                .map(ua -> ua.getAchievement().getGameId())
                .collect(Collectors.toSet());
        Map<Integer, Game> games = gameRepository.findAllById(gameIds).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));

        return recent.stream().map(ua -> {
            Game game = games.get(ua.getAchievement().getGameId());
            return new RecentAchievement(
                    ua.getAchievement().getName(),
                    ua.getAchievement().getIconUrl(),
                    game == null ? "" : game.getTitle(),
                    game == null ? 0 : game.getExternalGameId(),
                    ua.getCompletedAt(),
                    ua.getAchievement().getGlobalPercent());
        }).toList();
    }

    private List<NameCount> topGenres(int userId) {
        return collectionRepository.countByGenre(userId).stream()
                .limit(TOP_GENRES_LIMIT)
                .map(row -> new NameCount((String) row[0], ((Number) row[1]).longValue()))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static <K> Map<K, Long> toCounts(List<Object[]> rows) {
        Map<K, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((K) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private static double percent(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 1000.0 / whole) / 10.0;
    }

    record AchievementsResult(AchievementStats stats, List<GameProgress> games) {}
}
