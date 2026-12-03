package com.backend.service;

import com.backend.dto.GoalRequest;
import com.backend.dto.GoalResponse;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.Genre;
import com.backend.entity.Goal;
import com.backend.entity.User;
import com.backend.entity.UserAchievement;
import com.backend.entity.enums.ActivityType;
import com.backend.entity.enums.GoalType;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.AchievementRepository;
import com.backend.repository.ActivityRepository;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GoalRepository;
import com.backend.repository.UserAchievementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GoalServiceTest {

    @Mock private GoalRepository goalRepository;
    @Mock private CollectionRepository collectionRepository;
    @Mock private AchievementRepository achievementRepository;
    @Mock private UserAchievementRepository userAchievementRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private ActivityService activityService;
    @Mock private UserService userService;

    @InjectMocks private GoalService goalService;

    private final User alice = new User("alice", "pw");
    private Game hades;
    private Collection hadesEntry;
    private final List<Goal> goals = new ArrayList<>();

    @BeforeEach
    void setUp() {
        alice.setId(7);
        hades = new Game();
        hades.setId(3);
        hades.setExternalGameId(1145360);
        hades.setTitle("Hades");
        hades.setGenres(List.of(new Genre("Action"), new Genre("Indie"))); // ~7 h
        hadesEntry = new Collection(alice, hades);

        when(userService.findByUsername("alice")).thenReturn(alice);
        when(goalRepository.findAllForUser(7)).thenReturn(goals);
        when(goalRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(collectionRepository.findByUser_IdAndGame_ExternalGameId(7, 1145360L))
                .thenReturn(Optional.of(hadesEntry));
        when(collectionRepository.findByUser_IdAndGame_Id(7, 3)).thenReturn(Optional.of(hadesEntry));
    }

    private static UserAchievement completed(boolean done) {
        UserAchievement ua = new UserAchievement();
        ua.setCompleted(done);
        return ua;
    }

    @Test
    void finishGameShowsPlaytimeProgressUntilMarkedPlayed() {
        hadesEntry.setPlaytimeMinutes(210);
        goals.add(new Goal(alice, GoalType.FINISH_GAME, hades, 1, null));

        GoalResponse r = goalService.listGoals("alice").get(0);

        assertThat(r.description()).isEqualTo("Finish Hades");
        assertThat(r.status()).isEqualTo(GoalResponse.Status.ACTIVE);
        assertThat(r.progressLabel()).isEqualTo("3.5 of ~7 h played");
        assertThat(r.percent()).isEqualTo(50.0);
        verify(activityService, never()).goalCompleted(any(), any(), any());
    }

    @Test
    void finishGameCompletesOnceAndRecordsActivity() {
        hadesEntry.setPlayStatus(PlayStatus.PLAYED);
        Goal goal = new Goal(alice, GoalType.FINISH_GAME, hades, 1, null);
        goals.add(goal);

        GoalResponse r = goalService.listGoals("alice").get(0);
        goalService.listGoals("alice");

        assertThat(r.status()).isEqualTo(GoalResponse.Status.COMPLETED);
        assertThat(r.percent()).isEqualTo(100.0);
        assertThat(goal.getCompletedAt()).isNotNull();
        verify(activityService, times(1)).goalCompleted(alice, hades, "Finish Hades");
    }

    @Test
    void achievementPercentGoalComparesAgainstTarget() {
        when(achievementRepository.countByGameId(3)).thenReturn(10L);
        when(userAchievementRepository.findForUserAndGame(7, 3)).thenReturn(List.of(
                completed(true), completed(true), completed(false)));
        goals.add(new Goal(alice, GoalType.GAME_ACHIEVEMENTS, hades, 50, null));

        GoalResponse r = goalService.listGoals("alice").get(0);

        assertThat(r.progressLabel()).isEqualTo("2 / 10 achievements (20%)");
        assertThat(r.percent()).isEqualTo(40.0); // 20% of the way... to 50%
        assertThat(r.status()).isEqualTo(GoalResponse.Status.ACTIVE);
    }

    @Test
    void countGoalsOnlyCountActivityAfterTheGoalWasSet() {
        Goal goal = new Goal(alice, GoalType.FINISH_COUNT, null, 3, null);
        goals.add(goal);
        when(activityRepository.countDistinctGamesSince(7, ActivityType.FINISHED_GAME, goal.getCreatedAt()))
                .thenReturn(1L);

        GoalResponse r = goalService.listGoals("alice").get(0);

        assertThat(r.progressLabel()).isEqualTo("1 / 3 games finished");
        assertThat(r.percent()).isEqualTo(33.3);
    }

    @Test
    void pastDeadlineIsOverdue() {
        goals.add(new Goal(alice, GoalType.ACHIEVEMENT_COUNT, null, 5, LocalDate.now().minusDays(2)));

        GoalResponse r = goalService.listGoals("alice").get(0);

        assertThat(r.status()).isEqualTo(GoalResponse.Status.OVERDUE);
        assertThat(r.daysLeft()).isEqualTo(-2);
    }

    @Test
    void createRequiresTheGameToBeInTheCollection() {
        when(collectionRepository.findByUser_IdAndGame_ExternalGameId(7, 99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> goalService.createGoal("alice",
                new GoalRequest(GoalType.FINISH_GAME, 99L, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Add this game to your collection");
    }

    @Test
    void createRejectsGoalsAlreadyReached() {
        hadesEntry.setPlayStatus(PlayStatus.PLAYED);

        assertThatThrownBy(() -> goalService.createGoal("alice",
                new GoalRequest(GoalType.FINISH_GAME, 1145360L, null, null)))
                .hasMessageContaining("already marked as played");
    }

    @Test
    void createRejectsDuplicatesAndPastDeadlines() {
        goals.add(new Goal(alice, GoalType.FINISH_GAME, hades, 1, null));

        assertThatThrownBy(() -> goalService.createGoal("alice",
                new GoalRequest(GoalType.FINISH_GAME, 1145360L, null, null)))
                .hasMessageContaining("already have a goal like this");
        assertThatThrownBy(() -> goalService.createGoal("alice",
                new GoalRequest(GoalType.FINISH_COUNT, null, 2, LocalDate.now().minusDays(1))))
                .hasMessageContaining("past");
    }

    @Test
    void createSavesACountGoal() {
        GoalResponse r = goalService.createGoal("alice",
                new GoalRequest(GoalType.ACHIEVEMENT_COUNT, null, 10, LocalDate.now().plusDays(30)));

        assertThat(r.description()).isEqualTo("Unlock 10 achievements");
        assertThat(r.daysLeft()).isEqualTo(30);
        verify(goalRepository).save(any(Goal.class));
    }

    @Test
    void goalCompletedEventsDontTriggerAnotherCheck() {
        goalService.onActivityRecorded(new ActivityService.ActivityRecordedEvent(7, ActivityType.GOAL_COMPLETED));
        verify(goalRepository, never()).findAllForUser(anyInt());

        goalService.onActivityRecorded(new ActivityService.ActivityRecordedEvent(7, ActivityType.FINISHED_GAME));
        verify(goalRepository).findAllForUser(7);
    }
}
