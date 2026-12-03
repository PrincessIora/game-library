package com.backend.service;

import com.backend.dto.GameDetailsDto;
import com.backend.dto.SteamAchievementImportResponse;
import com.backend.entity.Game;
import com.backend.repository.GameRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fills in what a Steam library sync leaves out: store details (genres,
 * platforms, release date, description) and the achievement list, then
 * imports each user's Steam unlocks for the games they've played.
 *
 * Runs on one background thread, so a library of hundreds of games doesn't
 * hold up the request, and spaces out Steam Store calls to stay under its
 * rate limit (roughly 200 requests per 5 minutes).
 *
 * The queue lives in memory. Anything unfinished when the server stops is
 * still marked as needing sync in the database and gets queued again on the
 * next library sync or dashboard load.
 */
@Service
public class SteamEnrichmentService {

    private static final Logger log = LoggerFactory.getLogger(SteamEnrichmentService.class);

    private static final long STORE_CALL_SPACING_MS = 1_500;
    private static final long RATE_LIMIT_BACKOFF_MS = 60_000;
    // Web API (not the store), so a light touch is enough.
    private static final long IMPORT_SPACING_MS = 250;
    // After this many owned games in a row that Steam won't share unlocks
    // for, assume the account's game details are private and stop asking.
    private static final int PRIVATE_AFTER_REFUSALS = 3;

    private final GameRepository gameRepository;
    private final GameService gameService;
    private final AchievementService achievementService;
    private final SteamService steamService;
    private final SteamPlayerService steamPlayerService;
    private final TransactionTemplate transactionTemplate;

    private final Set<Integer> queued = ConcurrentHashMap.newKeySet();
    // Achievement imports, keyed "userId:gameId".
    private final Set<String> queuedImports = ConcurrentHashMap.newKeySet();
    private final Map<Integer, AtomicInteger> pendingImportsByUser = new ConcurrentHashMap<>();
    private final Map<Integer, AtomicInteger> refusalsInARow = new ConcurrentHashMap<>();
    private final Set<Integer> privateUsers = ConcurrentHashMap.newKeySet();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "steam-enrichment");
        t.setDaemon(true);
        return t;
    });

    public SteamEnrichmentService(
            GameRepository gameRepository,
            GameService gameService,
            AchievementService achievementService,
            SteamService steamService,
            SteamPlayerService steamPlayerService,
            PlatformTransactionManager transactionManager) {
        this.gameRepository = gameRepository;
        this.gameService = gameService;
        this.achievementService = achievementService;
        this.steamService = steamService;
        this.steamPlayerService = steamPlayerService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Queues games for enrichment; games already queued are skipped. */
    public void enqueue(Collection<Integer> gameIds) {
        for (int gameId : gameIds) {
            if (queued.add(gameId)) {
                worker.submit(() -> process(gameId));
            }
        }
    }

    public boolean isQueued(int gameId) {
        return queued.contains(gameId);
    }

    /**
     * Queues imports of this user's Steam unlocks. Runs after any game
     * enrichment queued before it, since the worker is first-in first-out.
     */
    public void enqueueAchievementImports(int userId, Collection<Integer> gameIds) {
        // A new batch gets a fresh chance, e.g. after the user goes public.
        privateUsers.remove(userId);
        refusalsInARow.remove(userId);

        AtomicInteger pending = pendingImportsByUser.computeIfAbsent(userId, id -> new AtomicInteger());
        for (int gameId : gameIds) {
            if (queuedImports.add(userId + ":" + gameId)) {
                pending.incrementAndGet();
                worker.submit(() -> importAchievements(userId, gameId));
            }
        }
    }

    public int pendingAchievementImports(int userId) {
        AtomicInteger pending = pendingImportsByUser.get(userId);
        return pending == null ? 0 : pending.get();
    }

    /** True once Steam refused enough of this user's owned games in a row. */
    public boolean achievementsLookPrivate(int userId) {
        return privateUsers.contains(userId);
    }

    private void importAchievements(int userId, int gameId) {
        try {
            if (privateUsers.contains(userId)) return;

            SteamAchievementImportResponse result = steamPlayerService.importAchievements(userId, gameId);

            if (result.available()) {
                refusalsInARow.remove(userId);
            } else if (refusalsInARow.computeIfAbsent(userId, id -> new AtomicInteger())
                    .incrementAndGet() >= PRIVATE_AFTER_REFUSALS) {
                privateUsers.add(userId);
            }

            Thread.sleep(IMPORT_SPACING_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.warn("Steam achievement import failed for user {} game {}: {}", userId, gameId, e.getMessage());
        } finally {
            queuedImports.remove(userId + ":" + gameId);
            AtomicInteger pending = pendingImportsByUser.get(userId);
            if (pending != null) pending.decrementAndGet();
        }
    }

    private void process(int gameId) {
        try {
            Game game = gameRepository.findById(gameId).orElse(null);
            if (game == null) return;

            if (game.getDetailsSyncedAt() == null) {
                GameDetailsDto details = fetchDetails(game.getExternalGameId());
                gameService.applySteamDetails(gameId, details);
                Thread.sleep(STORE_CALL_SPACING_MS);
            }

            if (game.getAchievementsSyncedAt() == null) {
                transactionTemplate.executeWithoutResult(status ->
                        gameRepository.findById(gameId)
                                .ifPresent(achievementService::syncIfNeeded));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            // Left unsynced in the DB, so it's retried on the next sync.
            log.warn("Steam enrichment failed for game {}: {}", gameId, e.getMessage());
        } finally {
            queued.remove(gameId);
        }
    }

    private GameDetailsDto fetchDetails(long appId) throws InterruptedException {
        try {
            return steamService.getGameDetails(appId);
        } catch (HttpClientErrorException.TooManyRequests e) {
            log.info("Steam store rate limit hit; pausing before retrying app {}", appId);
            Thread.sleep(RATE_LIMIT_BACKOFF_MS);
            return steamService.getGameDetails(appId);
        }
    }

    @PreDestroy
    void shutdown() {
        worker.shutdownNow();
    }
}
