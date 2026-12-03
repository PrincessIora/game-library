package com.backend.service;

import com.backend.dto.ActivityDto;
import com.backend.dto.ActivityFeedResponse;
import com.backend.entity.Achievement;
import com.backend.entity.Activity;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.enums.ActivityType;
import com.backend.entity.enums.FriendshipStatus;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.ActivityRepository;
import com.backend.repository.FriendshipRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Writes activity-feed events and reads the feed (the user's own events
 * plus their accepted site friends'). Each recorded event (other than a
 * completed goal) publishes an {@link ActivityRecordedEvent}, which
 * GoalService listens for to check the user's goals.
 */
@Service
public class ActivityService {

    public static final int MAX_PAGE_SIZE = 50;

    // Repeats of the same event inside this window are skipped, so toggling a
    // status or re-marking an achievement doesn't flood friends' feeds.
    private static final Duration REPEAT_WINDOW = Duration.ofHours(6);

    // Unlocks imported from Steam only make the feed if they're this recent;
    // a first import can bring in years of history.
    private static final Duration STEAM_UNLOCK_RECENCY = Duration.ofDays(7);

    // Achievements marked in the same game within this window are folded
    // into one "unlocked N achievements" event instead of one row each.
    private static final Duration MERGE_WINDOW = Duration.ofMinutes(30);

    private final ActivityRepository activityRepository;
    private final FriendshipRepository friendshipRepository;
    private final UserService userService;
    private final ApplicationEventPublisher events;

    public ActivityService(
            ActivityRepository activityRepository,
            FriendshipRepository friendshipRepository,
            UserService userService,
            ApplicationEventPublisher events) {
        this.activityRepository = activityRepository;
        this.friendshipRepository = friendshipRepository;
        this.userService = userService;
        this.events = events;
    }

    /** Published after an event is saved, inside the same transaction. */
    public record ActivityRecordedEvent(int userId, ActivityType type) {}

    public static Duration steamUnlockRecency() {
        return STEAM_UNLOCK_RECENCY;
    }

    // ---- Recording ----

    @Transactional
    public void gameAdded(User user, Game game, OwnershipStatus ownership) {
        Activity a = new Activity(user, ActivityType.GAME_ADDED, game);
        a.setDetail(ownership == null ? null : ownership.name());
        save(a);
    }

    /** Records starting or finishing a game; other changes aren't feed-worthy. */
    @Transactional
    public void playStatusChanged(User user, Game game, PlayStatus before, PlayStatus after) {
        if (after == null || after == before) return;

        ActivityType type = switch (after) {
            case PLAYING -> ActivityType.STARTED_PLAYING;
            case PLAYED -> ActivityType.FINISHED_GAME;
            default -> null;
        };
        if (type == null) return;

        if (activityRepository.existsByUser_IdAndTypeAndGame_IdAndCreatedAtAfter(
                user.getId(), type, game.getId(), Instant.now().minus(REPEAT_WINDOW))) {
            return;
        }
        save(new Activity(user, type, game));
    }

    @Transactional
    public void achievementUnlocked(User user, Game game, Achievement achievement) {
        if (activityRepository.existsByUser_IdAndTypeAndGame_IdAndDetailAndCreatedAtAfter(
                user.getId(), ActivityType.ACHIEVEMENT_UNLOCKED, game.getId(),
                achievement.getName(), Instant.now().minus(REPEAT_WINDOW))) {
            return;
        }

        Activity latest = activityRepository
                .findFirstByUser_IdAndTypeAndGame_IdOrderByIdDesc(
                        user.getId(), ActivityType.ACHIEVEMENT_UNLOCKED, game.getId())
                .filter(prev -> prev.getCreatedAt().isAfter(Instant.now().minus(MERGE_WINDOW)))
                .orElse(null);
        if (latest != null) {
            latest.setItemCount((latest.getItemCount() == null ? 1 : latest.getItemCount()) + 1);
            latest.setDetail(null);
            latest.setIconUrl(null);
            save(latest);
            return;
        }

        Activity a = new Activity(user, ActivityType.ACHIEVEMENT_UNLOCKED, game);
        a.setDetail(achievement.getName());
        a.setIconUrl(achievement.getIconUrl());
        save(a);
    }

    /** Several achievements newly imported from Steam for one game. */
    @Transactional
    public void steamAchievementsUnlocked(User user, Game game, int count) {
        if (count <= 0) return;
        Activity a = new Activity(user, ActivityType.ACHIEVEMENT_UNLOCKED, game);
        a.setItemCount(count);
        save(a);
    }

    @Transactional
    public void librarySynced(User user, int gamesAdded) {
        if (gamesAdded <= 0) return;
        Activity a = new Activity(user, ActivityType.LIBRARY_SYNCED, null);
        a.setItemCount(gamesAdded);
        save(a);
    }

    /** Doesn't publish an event, so goal checks can't loop. */
    @Transactional
    public void goalCompleted(User user, Game game, String description) {
        Activity a = new Activity(user, ActivityType.GOAL_COMPLETED, game);
        a.setDetail(description);
        activityRepository.save(a);
    }

    private void save(Activity activity) {
        activityRepository.save(activity);
        events.publishEvent(new ActivityRecordedEvent(activity.getUser().getId(), activity.getType()));
    }

    // ---- Reading ----

    @Transactional(readOnly = true)
    public ActivityFeedResponse getFeed(String username, Integer beforeId, int limit) {
        User me = userService.findByUsername(username);
        if (me == null) {
            throw new IllegalArgumentException("User not found");
        }
        int size = Math.max(1, Math.min(limit, MAX_PAGE_SIZE));

        Set<Integer> userIds = new LinkedHashSet<>();
        userIds.add(me.getId());
        friendshipRepository.findAllInvolving(me.getId()).stream()
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .forEach(f -> userIds.add(f.otherUser(me.getId()).getId()));

        // Ask for one extra row to know whether there's another page.
        List<Activity> rows = activityRepository.findFeed(userIds, beforeId, PageRequest.of(0, size + 1));
        boolean hasMore = rows.size() > size;
        List<Activity> page = hasMore ? rows.subList(0, size) : rows;

        List<ActivityDto> items = page.stream().map(a -> toDto(a, me.getId())).toList();
        Integer nextBeforeId = hasMore ? page.get(page.size() - 1).getId() : null;
        return new ActivityFeedResponse(items, nextBeforeId, userIds.size() - 1);
    }

    private static ActivityDto toDto(Activity a, int myId) {
        Game game = a.getGame();
        return new ActivityDto(
                a.getId(),
                a.getUser().getUsername(),
                a.getUser().getId() == myId,
                a.getType(),
                game == null ? null : game.getExternalGameId(),
                game == null ? null : game.getTitle(),
                game == null ? null : game.getCoverUrl(),
                a.getDetail(),
                a.getIconUrl(),
                a.getItemCount(),
                a.getCreatedAt());
    }
}
