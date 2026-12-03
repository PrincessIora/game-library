package com.backend.service;

import com.backend.dto.GameDetailsDto;
import com.backend.dto.SteamAchievementImportResponse;
import com.backend.dto.SteamGameStatsResponse;
import com.backend.dto.SteamPlayerAchievementDto;
import com.backend.entity.Achievement;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.UserAchievement;
import com.backend.repository.AchievementRepository;
import com.backend.repository.GameRepository;
import com.backend.repository.UserAchievementRepository;
import com.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Per-player Steam data for one game: importing the user's unlocked
 * achievements and reading their game stats.
 *
 * Steam calls are made outside any DB transaction; only the writes that
 * follow run in one, so a slow Steam response never holds a transaction.
 */
@Service
public class SteamPlayerService {

    private static final Logger log = LoggerFactory.getLogger(SteamPlayerService.class);

    private final SteamService steamService;
    private final AchievementService achievementService;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final GameRepository gameRepository;
    private final GameService gameService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final TransactionTemplate tx;
    private final ActivityService activityService;

    public SteamPlayerService(
            SteamService steamService,
            AchievementService achievementService,
            AchievementRepository achievementRepository,
            UserAchievementRepository userAchievementRepository,
            GameRepository gameRepository,
            GameService gameService,
            UserService userService,
            UserRepository userRepository,
            PlatformTransactionManager transactionManager,
            ActivityService activityService) {
        this.steamService = steamService;
        this.achievementService = achievementService;
        this.achievementRepository = achievementRepository;
        this.userAchievementRepository = userAchievementRepository;
        this.gameRepository = gameRepository;
        this.gameService = gameService;
        this.userService = userService;
        this.userRepository = userRepository;
        this.tx = new TransactionTemplate(transactionManager);
        this.activityService = activityService;
    }

    /** For the achievements page: import the signed-in user's unlocks for one game. */
    public SteamAchievementImportResponse importAchievements(String username, long steamAppId) {
        User user = requireLinkedUser(username);
        Game game = findOrImportGame(steamAppId);
        return importAchievements(user.getId(), game.getId());
    }

    /**
     * Marks the user's Steam unlocks for this game as complete, dated with
     * Steam's unlock time. Only ever adds completions: achievements marked
     * by hand, or not unlocked on Steam, are left as they are. Also
     * refreshes the game's global unlock percentages.
     */
    public SteamAchievementImportResponse importAchievements(int userId, int gameId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || user.getSteamId() == null) {
            return SteamAchievementImportResponse.unavailable(0);
        }

        // The game's achievement list must be in the DB to attach unlocks to.
        Game game = tx.execute(status -> {
            Game g = gameRepository.findById(gameId).orElse(null);
            if (g != null) achievementService.syncIfNeeded(g);
            return g;
        });
        if (game == null) {
            return SteamAchievementImportResponse.unavailable(0);
        }

        int total = (int) achievementRepository.countByGameId(gameId);
        if (total == 0) {
            // Nothing to import; skip the Steam calls.
            return new SteamAchievementImportResponse(true, 0, 0, 0);
        }

        Optional<List<SteamPlayerAchievementDto>> unlocks =
                steamService.getPlayerAchievements(user.getSteamId(), game.getExternalGameId());
        Map<String, Double> percentages = globalPercentages(game.getExternalGameId());

        return tx.execute(status -> {
            List<Achievement> achievements = achievementRepository.findByGameId(gameId);
            updatePercentages(achievements, percentages);

            if (unlocks.isEmpty()) {
                return SteamAchievementImportResponse.unavailable(total);
            }

            Map<String, Achievement> byApiName = achievements.stream()
                    .collect(Collectors.toMap(Achievement::getApiName, Function.identity(), (a, b) -> a));
            Map<Integer, UserAchievement> existing = userAchievementRepository
                    .findForUserAndGame(userId, gameId).stream()
                    .collect(Collectors.toMap(ua -> ua.getAchievement().getId(), Function.identity()));

            int unlocked = 0, imported = 0, recent = 0;
            LocalDateTime recentCutoff = LocalDateTime.now().minus(ActivityService.steamUnlockRecency());
            List<UserAchievement> toSave = new ArrayList<>();

            for (SteamPlayerAchievementDto unlock : unlocks.get()) {
                Achievement achievement = byApiName.get(unlock.apiName());
                if (!unlock.achieved() || achievement == null) continue;
                unlocked++;

                UserAchievement entry = existing.get(achievement.getId());
                if (entry != null && entry.isCompleted()) continue;

                if (entry == null) entry = new UserAchievement(user, achievement);
                entry.setCompleted(true);
                entry.setCompletedAt(unlock.unlockTime() == null
                        ? LocalDateTime.now()
                        : LocalDateTime.ofInstant(unlock.unlockTime(), ZoneId.systemDefault()));
                entry.setFromSteam(true);
                toSave.add(entry);
                imported++;
                if (entry.getCompletedAt().isAfter(recentCutoff)) recent++;
            }

            userAchievementRepository.saveAll(toSave);
            // Only fresh unlocks go in the feed, not years of history.
            activityService.steamAchievementsUnlocked(user, game, recent);
            return new SteamAchievementImportResponse(true, unlocked, imported, total);
        });
    }

    public SteamGameStatsResponse getStats(String username, long steamAppId) {
        User user = requireLinkedUser(username);
        return steamService.getUserStatsForGame(user.getSteamId(), steamAppId)
                .map(stats -> new SteamGameStatsResponse(true, stats))
                .orElseGet(SteamGameStatsResponse::unavailable);
    }

    // Percentages are a nice-to-have; never fail an import over them.
    private Map<String, Double> globalPercentages(long steamAppId) {
        try {
            return steamService.getGlobalAchievementPercentages(steamAppId);
        } catch (RuntimeException e) {
            log.warn("Could not fetch global achievement percentages for app {}: {}", steamAppId, e.getMessage());
            return Map.of();
        }
    }

    private void updatePercentages(List<Achievement> achievements, Map<String, Double> percentages) {
        if (percentages.isEmpty()) return;

        List<Achievement> changed = new ArrayList<>();
        for (Achievement a : achievements) {
            Double percent = percentages.get(a.getApiName());
            if (percent != null && !percent.equals(a.getGlobalPercent())) {
                a.setGlobalPercent(percent);
                changed.add(a);
            }
        }
        achievementRepository.saveAll(changed);
    }

    private Game findOrImportGame(long steamAppId) {
        if (steamAppId <= 0) {
            throw new IllegalArgumentException("A valid Steam App ID is required");
        }

        return gameRepository.findByExternalGameId(steamAppId).orElseGet(() -> {
            GameDetailsDto details = steamService.getGameDetails(steamAppId);
            if (details == null) {
                throw new IllegalArgumentException("Game details could not be found on Steam");
            }
            return gameService.importSteamGame(steamAppId, details);
        });
    }

    private User requireLinkedUser(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        if (user.getSteamId() == null) {
            throw new IllegalArgumentException("Connect your Steam account first.");
        }
        return user;
    }
}
