package com.backend.service;

import com.backend.dto.GameDetailsDto;
import com.backend.dto.UserAchievementResponse;
import com.backend.entity.Achievement;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.UserAchievement;
import com.backend.repository.AchievementRepository;
import com.backend.repository.GameRepository;
import com.backend.repository.UserAchievementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// Every method is scoped to the signed-in user, so users can only
// read and change their own achievement progress.
@Service
public class UserAchievementService {

    private final UserAchievementRepository repo;
    private final AchievementRepository achievementRepository;
    private final AchievementService achievementService;
    private final GameRepository gameRepository;
    private final GameService gameService;
    private final SteamService steamService;
    private final UserService userService;
    private final ActivityService activityService;

    public UserAchievementService(
            UserAchievementRepository repo,
            AchievementRepository achievementRepository,
            AchievementService achievementService,
            GameRepository gameRepository,
            GameService gameService,
            SteamService steamService,
            UserService userService,
            ActivityService activityService) {
        this.repo = repo;
        this.achievementRepository = achievementRepository;
        this.achievementService = achievementService;
        this.gameRepository = gameRepository;
        this.gameService = gameService;
        this.steamService = steamService;
        this.userService = userService;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public List<UserAchievementResponse> getMyProgress(String username, long steamAppId) {
        User user = requireUser(username);

        // A game nobody has saved yet can't have any progress.
        return gameRepository.findByExternalGameId(steamAppId)
                .map(game -> repo.findForUserAndGame(user.getId(), game.getId())
                        .stream()
                        .map(this::toResponse)
                        .toList())
                .orElse(List.of());
    }

    @Transactional
    public UserAchievementResponse setCompleted(
            String username,
            long steamAppId,
            String apiName,
            boolean completed) {

        if (steamAppId <= 0) {
            throw new IllegalArgumentException("A valid Steam App ID is required");
        }

        User user = requireUser(username);
        Game game = findOrImportGame(steamAppId);
        Achievement achievement = findOrImportAchievement(game, steamAppId, apiName);

        UserAchievement entry = repo
                .findByUser_IdAndAchievement_Id(user.getId(), achievement.getId())
                .orElseGet(() -> new UserAchievement(user, achievement));

        boolean newlyCompleted = completed && !entry.isCompleted();
        if (completed) {
            // Re-marking an already completed achievement keeps the original date.
            if (!entry.isCompleted() || entry.getCompletedAt() == null) {
                entry.setCompletedAt(LocalDateTime.now());
            }
        } else {
            entry.setCompletedAt(null);
        }
        entry.setCompleted(completed);
        // Marked by hand now, so it no longer reflects a Steam unlock.
        entry.setFromSteam(false);

        UserAchievementResponse response = toResponse(repo.save(entry));
        if (newlyCompleted) {
            activityService.achievementUnlocked(user, game, achievement);
        }
        return response;
    }

    private Game findOrImportGame(long steamAppId) {
        return gameRepository.findByExternalGameId(steamAppId).orElseGet(() -> {
            GameDetailsDto details = steamService.getGameDetails(steamAppId);

            if (details == null) {
                throw new IllegalArgumentException(
                        "Game details could not be found on Steam");
            }

            return gameService.importSteamGame(steamAppId, details);
        });
    }

    // Achievements are stored the first time anyone marks one for this game.
    private Achievement findOrImportAchievement(Game game, long steamAppId, String apiName) {
        return achievementRepository.findByGameIdAndApiName(game.getId(), apiName)
                .orElseGet(() -> {
                    achievementService.importSteamAchievements(steamAppId);

                    return achievementRepository
                            .findByGameIdAndApiName(game.getId(), apiName)
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "This game has no achievement named " + apiName));
                });
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);

        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }

        return user;
    }

    private UserAchievementResponse toResponse(UserAchievement entry) {
        return new UserAchievementResponse(
                entry.getAchievement().getApiName(),
                entry.isCompleted(),
                entry.getCompletedAt(),
                entry.isFromSteam());
    }
}
