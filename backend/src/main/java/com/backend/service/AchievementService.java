package com.backend.service;

import com.backend.dto.AchievementDto;
import com.backend.entity.Achievement;
import com.backend.entity.Game;
import com.backend.repository.AchievementRepository;
import com.backend.repository.GameRepository;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AchievementService {
    private static final Logger log = LoggerFactory.getLogger(AchievementService.class);

    private final AchievementRepository repo;
    private final GameRepository gameRepository;
    private final SteamService steamService;

    public AchievementService(
            AchievementRepository repo,
            GameRepository gameRepository,
            SteamService steamService) {
        this.repo = repo;
        this.gameRepository = gameRepository;
        this.steamService = steamService;
    }

    public List<Achievement> getAllAchievements() {
        return repo.findAll();
    }

    public Achievement getAchievementById(int id) {
        return repo.findById(id).orElse(null);
    }

    public Achievement findByName(String name) {
        return repo
                .findByNameIgnoreCase(name)
                .orElse(null);
    }

    public List<Achievement> getAchievementsByName(String name) {
        return repo.findByNameContainingIgnoreCase(name);
    }

    public void addAchievement(Achievement achievement) {
        if (findByName(achievement.getName()) != null) {
            throw new IllegalArgumentException("Achievement with name " + achievement.getName() + " already exists");
        }
        repo.save(achievement);
    }

    public boolean updateAchievement(int id, Achievement achievement) {
        Achievement existing = repo.findById(id).orElse(null);

        if (existing == null) {
            return false;
        }

        existing.setName(achievement.getName());
        existing.setDescription(achievement.getDescription());
        existing.setIconUrl(achievement.getIconUrl());
        repo.save(existing);
        return true;
    }

    public boolean deleteAchievement(int id) {
        Achievement achievement = repo.findById(id).orElse(null);
        if (achievement != null) {
            repo.delete(achievement);
            return true;
        }
        return false;
    }


    @Transactional
    public List<Achievement> importSteamAchievements(long appId) {
        // Find the game already saved in your database.
        Game game = gameRepository.findByExternalGameId(appId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Import the game before importing its achievements."
                ));

        // Fetch achievement definitions from Steam.
        List<AchievementDto> steamAchievements =
                steamService.getAchievements(appId);

        saveSteamAchievements(game, steamAchievements);

        return repo.findByGameId(game.getId());
    }

    // Imports a game's achievement list the first time it's needed.
    // A Steam failure is logged and skipped (and retried next time) rather
    // than thrown, so it never breaks the caller, e.g. adding a game.
    // The Steam call happens before any DB work, so a failure there can't
    // mark the caller's transaction for rollback.
    public void syncIfNeeded(Game game) {
        if (game.getAchievementsSyncedAt() != null) {
            return;
        }

        List<AchievementDto> steamAchievements;
        try {
            steamAchievements = steamService.getAchievements(game.getExternalGameId());
        } catch (org.springframework.web.client.HttpClientErrorException.Forbidden e) {
            // Delisted/removed apps answer 403 with an empty {"game":{}} schema:
            // they have no achievements, so record that instead of retrying forever.
            if (!e.getResponseBodyAsString().contains("\"game\"")) {
                log.warn("Could not fetch Steam achievements for app {}: {}",
                        game.getExternalGameId(), e.getMessage());
                return;
            }
            steamAchievements = List.of();
        } catch (RuntimeException e) {
            log.warn("Could not fetch Steam achievements for app {}: {}",
                    game.getExternalGameId(), e.getMessage());
            return;
        }

        saveSteamAchievements(game, steamAchievements);
    }

    private void saveSteamAchievements(Game game, List<AchievementDto> steamAchievements) {
        for (AchievementDto dto : steamAchievements) {
            // Skip entries without a usable Steam identifier.
            if (dto.apiName() == null || dto.apiName().isBlank()) {
                continue;
            }

            Achievement achievement =
                    repo.findByGameIdAndApiName(game.getId(), dto.apiName())
                            .orElseGet(Achievement::new);

            achievement.setGameId(game.getId());
            achievement.setApiName(dto.apiName());
            achievement.setName(dto.name());
            achievement.setDescription(dto.description());
            achievement.setIconUrl(dto.iconUrl());
            achievement.setIconGrayUrl(dto.iconGrayUrl());
            achievement.setHidden(dto.hidden());

            repo.save(achievement);
        }

        game.setAchievementsSyncedAt(LocalDateTime.now());
        gameRepository.save(game);
    }
}
