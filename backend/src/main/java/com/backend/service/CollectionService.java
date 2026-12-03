
package com.backend.service;

import com.backend.dto.CollectionFilterOptions;
import com.backend.dto.CollectionRequest;
import com.backend.dto.CollectionResponse;
import com.backend.dto.CollectionSearchRequest;
import com.backend.dto.GameDetailsDto;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.Genre;
import com.backend.entity.Platform;
import com.backend.entity.User;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GameRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CollectionService {

    private final CollectionRepository collectionRepository;
    private final GameRepository gameRepository;
    private final UserService userService;
    private final GameService gameService;
    private final SteamService steamService;
    private final AchievementService achievementService;
    private final ActivityService activityService;

    public CollectionService(
            CollectionRepository collectionRepository,
            GameRepository gameRepository,
            UserService userService,
            GameService gameService,
            SteamService steamService,
            AchievementService achievementService,
            ActivityService activityService) {
        this.collectionRepository = collectionRepository;
        this.gameRepository = gameRepository;
        this.userService = userService;
        this.gameService = gameService;
        this.steamService = steamService;
        this.achievementService = achievementService;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public List<CollectionResponse> getMyCollection(String username) {
        User user = requireUser(username);

        return collectionRepository.findAllByUser_Id(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CollectionResponse> searchMyCollection(
            String username,
            CollectionSearchRequest filters) {

        User user = requireUser(username);

        return collectionRepository.search(
                        user.getId(),
                        blankToNull(filters.search()),
                        filters.ownershipStatus(),
                        filters.playStatus(),
                        blankToNull(filters.genre()),
                        blankToNull(filters.platform()),
                        buildSort(filters.sort(), filters.direction()))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CollectionFilterOptions getFilterOptions(String username) {
        User user = requireUser(username);

        return new CollectionFilterOptions(
                collectionRepository.findGenreNamesByUserId(user.getId()),
                collectionRepository.findPlatformNamesByUserId(user.getId()));
    }

    @Transactional
    public CollectionResponse addGame(
            String username,
            CollectionRequest request) {

        if (request == null || request.steamAppId() <= 0) {
            throw new IllegalArgumentException("A valid Steam App ID is required");
        }

        User user = requireUser(username);

        Game game = gameRepository
                .findByExternalGameId(request.steamAppId())
                .orElseGet(() -> importGame(request.steamAppId()));

        if (collectionRepository.existsByUser_IdAndGame_Id(
                user.getId(), game.getId())) {
            throw new IllegalArgumentException(
                    "This game is already in your collection");
        }

        Collection entry = new Collection(user, game);
        entry.setOwnershipStatus(
                request.ownershipStatus() == null
                        ? OwnershipStatus.WANTED
                        : request.ownershipStatus());

        entry.setPlayStatus(
                request.playStatus() == null
                        ? PlayStatus.NOT_YET_PLAYED
                        : request.playStatus());

        CollectionResponse response = toResponse(collectionRepository.save(entry));
        activityService.gameAdded(user, game, entry.getOwnershipStatus());

        // Needed for dashboard achievement totals.
        achievementService.syncIfNeeded(game);

        return response;
    }

    @Transactional
    public CollectionResponse updateGame(
            String username,
            int entryId,
            OwnershipStatus ownershipStatus,
            PlayStatus playStatus) {

        User user = requireUser(username);

        Collection entry = collectionRepository
                .findByIdAndUser_Id(entryId, user.getId())
                .orElseThrow(() ->
                        new CollectionNotFoundException(
                                "Collection entry not found"));

        if (ownershipStatus != null) {
            entry.setOwnershipStatus(ownershipStatus);
        }

        PlayStatus before = entry.getPlayStatus();
        if (playStatus != null) {
            entry.setPlayStatus(playStatus);
        }

        CollectionResponse response = toResponse(collectionRepository.save(entry));
        activityService.playStatusChanged(user, entry.getGame(), before, entry.getPlayStatus());
        return response;
    }

    /** Sets the user's own hours-to-beat for a game; null goes back to the estimate. */
    @Transactional
    public CollectionResponse setHoursToBeat(String username, int entryId, Integer hours) {
        if (hours != null && (hours < 1 || hours > 1000)) {
            throw new IllegalArgumentException("Hours to beat must be between 1 and 1000");
        }

        User user = requireUser(username);
        Collection entry = collectionRepository
                .findByIdAndUser_Id(entryId, user.getId())
                .orElseThrow(() ->
                        new CollectionNotFoundException(
                                "Collection entry not found"));

        entry.setCustomHoursToBeat(hours);
        return toResponse(collectionRepository.save(entry));
    }

    @Transactional
    public void removeGame(String username, int entryId) {
        User user = requireUser(username);

        Collection entry = collectionRepository
                .findByIdAndUser_Id(entryId, user.getId())
                .orElseThrow(() ->
                        new CollectionNotFoundException(
                                "Collection entry not found"));

        collectionRepository.delete(entry);
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);

        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }

        return user;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // Release dates are stored as ISO yyyy-MM-dd strings, so they sort
    // chronologically as text. Games without a date always go last.
    private Sort buildSort(String sort, String direction) {
        Sort.Direction dir = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        Sort.Order byTitle = new Sort.Order(dir, "game.title").ignoreCase();

        if ("releaseDate".equals(sort)) {
            return Sort.by(
                    new Sort.Order(dir, "game.releaseDate").nullsLast(),
                    byTitle.with(Sort.Direction.ASC));
        }

        return Sort.by(byTitle);
    }

    private Game importGame(long steamAppId) {
        GameDetailsDto details = steamService.getGameDetails(steamAppId);

        if (details == null) {
            throw new IllegalArgumentException(
                    "Game details could not be found on Steam");
        }

        return gameService.importSteamGame(steamAppId, details);
    }

    CollectionResponse toResponse(Collection entry) {
        Game game = entry.getGame();

        return new CollectionResponse(
                entry.getId(),
                game.getId(),
                game.getExternalGameId(),
                game.getTitle(),
                game.getCoverUrl(),
                game.getReleaseDate(),
                game.getGenres().stream().map(Genre::getName).toList(),
                game.getPlatforms().stream().map(Platform::getName).toList(),
                entry.getOwnershipStatus(),
                entry.getPlayStatus(),
                entry.getPlaytimeMinutes(),
                TimeToBeatEstimator.estimateHours(entry),
                entry.getCustomHoursToBeat(),
                TimeToBeatEstimator.hoursToBeat(entry)
        );
    }

    public static class CollectionNotFoundException
            extends RuntimeException {
        public CollectionNotFoundException(String message) {
            super(message);
        }
    }
}
