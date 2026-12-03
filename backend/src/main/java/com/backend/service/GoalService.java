package com.backend.service;

import com.backend.dto.GoalRequest;
import com.backend.dto.GoalResponse;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.Goal;
import com.backend.entity.User;
import com.backend.entity.enums.ActivityType;
import com.backend.entity.enums.GoalType;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.AchievementRepository;
import com.backend.repository.ActivityRepository;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GoalRepository;
import com.backend.repository.UserAchievementRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Completion goals. Progress is never stored: it's worked out from the
 * collection, achievements and activity feed whenever goals are read or the
 * user records new activity, and completedAt is stamped (with a feed event)
 * the first time a goal's target is reached.
 *
 * Count goals only count what happens after the goal was set: games marked
 * PLAYED (from the activity feed) and achievements whose completion time is
 * after the goal's creation (Steam unlock times are used for imported ones).
 */
@Service
public class GoalService {

    private static final int MAX_ACTIVE_GOALS = 25;

    private final GoalRepository goalRepository;
    private final CollectionRepository collectionRepository;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final ActivityRepository activityRepository;
    private final ActivityService activityService;
    private final UserService userService;

    public GoalService(
            GoalRepository goalRepository,
            CollectionRepository collectionRepository,
            AchievementRepository achievementRepository,
            UserAchievementRepository userAchievementRepository,
            ActivityRepository activityRepository,
            ActivityService activityService,
            UserService userService) {
        this.goalRepository = goalRepository;
        this.collectionRepository = collectionRepository;
        this.achievementRepository = achievementRepository;
        this.userAchievementRepository = userAchievementRepository;
        this.activityRepository = activityRepository;
        this.activityService = activityService;
        this.userService = userService;
    }

    @Transactional
    public List<GoalResponse> listGoals(String username) {
        User user = requireUser(username);
        return goalRepository.findAllForUser(user.getId()).stream()
                .map(goal -> {
                    Progress p = progress(goal);
                    completeIfReached(goal, p);
                    return toResponse(goal, p);
                })
                .toList();
    }

    @Transactional
    public GoalResponse createGoal(String username, GoalRequest request) {
        User user = requireUser(username);
        GoalType type = request.type();

        if (request.deadline() != null && request.deadline().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("The deadline can't be in the past");
        }

        List<Goal> existing = goalRepository.findAllForUser(user.getId());
        if (existing.stream().filter(g -> g.getCompletedAt() == null).count() >= MAX_ACTIVE_GOALS) {
            throw new IllegalArgumentException(
                    "You already have " + MAX_ACTIVE_GOALS + " goals in progress. Finish or remove one first.");
        }

        Game game = null;
        int target;
        if (type.needsGame()) {
            if (request.steamAppId() == null) {
                throw new IllegalArgumentException("Choose a game from your collection for this goal");
            }
            Collection entry = collectionRepository
                    .findByUser_IdAndGame_ExternalGameId(user.getId(), request.steamAppId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Add this game to your collection before setting a goal for it"));
            game = entry.getGame();

            int gameId = game.getId();
            boolean duplicate = existing.stream().anyMatch(g -> g.getCompletedAt() == null
                    && g.getType() == type && g.getGame() != null && g.getGame().getId() == gameId);
            if (duplicate) {
                throw new IllegalArgumentException("You already have a goal like this for " + game.getTitle());
            }

            if (type == GoalType.FINISH_GAME) {
                if (entry.getPlayStatus() == PlayStatus.PLAYED) {
                    throw new IllegalArgumentException(game.getTitle() + " is already marked as played");
                }
                target = 1;
            } else {
                target = request.target() == null ? 100 : request.target();
                if (target > 100) {
                    throw new IllegalArgumentException("Achievement goals are a percentage from 1 to 100");
                }
                if (achievementRepository.countByGameId(gameId) == 0) {
                    throw new IllegalArgumentException(game.getTitle() + " has no achievements to aim for");
                }
            }
        } else {
            if (request.target() == null) {
                throw new IllegalArgumentException("Enter how many you're aiming for");
            }
            target = request.target();
        }

        Goal goal = new Goal(user, type, game, target, request.deadline());
        Progress p = progress(goal);
        if (p.reached()) {
            throw new IllegalArgumentException("You've already reached that goal. Try aiming a bit higher!");
        }
        return toResponse(goalRepository.save(goal), p);
    }

    @Transactional
    public void deleteGoal(String username, int goalId) {
        User user = requireUser(username);
        Goal goal = goalRepository.findByIdAndUser_Id(goalId, user.getId())
                .orElseThrow(() -> new GoalNotFoundException("Goal not found"));
        goalRepository.delete(goal);
    }

    /** Re-checks the user's open goals whenever they record new activity. */
    @EventListener
    public void onActivityRecorded(ActivityService.ActivityRecordedEvent event) {
        if (event.type() == ActivityType.GOAL_COMPLETED) return;
        evaluate(event.userId());
    }

    @Transactional
    public void evaluate(int userId) {
        for (Goal goal : goalRepository.findAllForUser(userId)) {
            if (goal.getCompletedAt() == null) {
                completeIfReached(goal, progress(goal));
            }
        }
    }

    private void completeIfReached(Goal goal, Progress p) {
        if (goal.getCompletedAt() != null || !p.reached()) return;
        goal.setCompletedAt(Instant.now());
        goalRepository.save(goal);
        activityService.goalCompleted(goal.getUser(), goal.getGame(), describe(goal));
    }

    // ---- Progress ----

    record Progress(long current, double percent, String label, boolean reached) {}

    Progress progress(Goal goal) {
        int userId = goal.getUser().getId();
        return switch (goal.getType()) {
            case FINISH_GAME -> finishGameProgress(goal, userId);
            case GAME_ACHIEVEMENTS -> gameAchievementProgress(goal, userId);
            case FINISH_COUNT -> countProgress(goal,
                    activityRepository.countDistinctGamesSince(
                            userId, ActivityType.FINISHED_GAME, goal.getCreatedAt()),
                    "games finished");
            case ACHIEVEMENT_COUNT -> countProgress(goal,
                    userAchievementRepository.countByUser_IdAndCompletedTrueAndCompletedAtAfter(
                            userId, LocalDateTime.ofInstant(goal.getCreatedAt(), ZoneId.systemDefault())),
                    "achievements unlocked");
        };
    }

    // Done once the game is marked PLAYED. Until then the bar shows playtime
    // against the time-to-beat estimate (capped below 100%).
    private Progress finishGameProgress(Goal goal, int userId) {
        Collection entry = collectionRepository
                .findByUser_IdAndGame_Id(userId, goal.getGame().getId())
                .orElse(null);
        if (entry == null) {
            return new Progress(0, 0, "No longer in your collection", false);
        }
        if (entry.getPlayStatus() == PlayStatus.PLAYED) {
            return new Progress(1, 100, "Finished!", true);
        }

        Integer hoursToBeat = TimeToBeatEstimator.hoursToBeat(entry);
        double played = entry.getPlaytimeMinutes() == null ? 0 : entry.getPlaytimeMinutes() / 60.0;
        if (hoursToBeat == null || hoursToBeat == 0) {
            return new Progress(0, 0,
                    played > 0 ? String.format("%.1f h played", played) : "Not finished yet", false);
        }
        double percent = Math.min(99, round1(played / hoursToBeat * 100));
        return new Progress(0, percent,
                String.format("%.1f of ~%d h played", played, hoursToBeat), false);
    }

    private Progress gameAchievementProgress(Goal goal, int userId) {
        int gameId = goal.getGame().getId();
        long total = achievementRepository.countByGameId(gameId);
        long completed = userAchievementRepository.findForUserAndGame(userId, gameId).stream()
                .filter(ua -> ua.isCompleted())
                .count();
        if (total == 0) {
            return new Progress(0, 0, "No achievements on record yet", false);
        }
        completed = Math.min(completed, total);
        double completion = round1(completed * 100.0 / total);
        boolean reached = completed * 100 >= (long) goal.getTarget() * total;
        double percent = reached ? 100 : Math.min(99, round1(completion / goal.getTarget() * 100));
        return new Progress(
                Math.round(completion),
                percent,
                completed + " / " + total + " achievements (" + trim(completion) + "%)",
                reached);
    }

    private Progress countProgress(Goal goal, long current, String unit) {
        boolean reached = current >= goal.getTarget();
        double percent = reached ? 100 : round1(current * 100.0 / goal.getTarget());
        return new Progress(current, percent, Math.min(current, goal.getTarget()) + " / "
                + goal.getTarget() + " " + unit, reached);
    }

    // ---- Mapping ----

    static String describe(Goal goal) {
        String title = goal.getGame() == null ? "" : goal.getGame().getTitle();
        int t = goal.getTarget();
        return switch (goal.getType()) {
            case FINISH_GAME -> "Finish " + title;
            case GAME_ACHIEVEMENTS -> t >= 100
                    ? "Get every achievement in " + title
                    : "Get " + t + "% of the achievements in " + title;
            case FINISH_COUNT -> "Finish " + t + (t == 1 ? " game" : " games");
            case ACHIEVEMENT_COUNT -> "Unlock " + t + (t == 1 ? " achievement" : " achievements");
        };
    }

    private GoalResponse toResponse(Goal goal, Progress p) {
        Game game = goal.getGame();
        Long daysLeft = goal.getDeadline() == null
                ? null
                : ChronoUnit.DAYS.between(LocalDate.now(), goal.getDeadline());

        GoalResponse.Status status;
        if (goal.getCompletedAt() != null) status = GoalResponse.Status.COMPLETED;
        else if (daysLeft != null && daysLeft < 0) status = GoalResponse.Status.OVERDUE;
        else status = GoalResponse.Status.ACTIVE;

        // A completed goal stays full even if, say, the game is later removed.
        double percent = status == GoalResponse.Status.COMPLETED ? 100 : p.percent();

        return new GoalResponse(
                goal.getId(),
                goal.getType(),
                describe(goal),
                game == null ? null : game.getExternalGameId(),
                game == null ? null : game.getTitle(),
                game == null ? null : game.getCoverUrl(),
                goal.getTarget(),
                p.current(),
                percent,
                p.label(),
                status,
                goal.getDeadline(),
                daysLeft,
                goal.getCreatedAt(),
                goal.getCompletedAt());
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        return user;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static String trim(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    public static class GoalNotFoundException extends RuntimeException {
        public GoalNotFoundException(String message) {
            super(message);
        }
    }
}
