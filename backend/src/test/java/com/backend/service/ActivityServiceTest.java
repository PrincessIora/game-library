package com.backend.service;

import com.backend.dto.ActivityFeedResponse;
import com.backend.entity.Activity;
import com.backend.entity.Friendship;
import com.backend.entity.Game;
import com.backend.entity.User;
import com.backend.entity.enums.ActivityType;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.ActivityRepository;
import com.backend.repository.FriendshipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ActivityServiceTest {

    @Mock private ActivityRepository activityRepository;
    @Mock private FriendshipRepository friendshipRepository;
    @Mock private UserService userService;
    @Mock private ApplicationEventPublisher events;

    @InjectMocks private ActivityService activityService;

    private final User alice = new User("alice", "pw");
    private final User bob = new User("bob", "pw");
    private final User carol = new User("carol", "pw");
    private final Game game = new Game();

    @BeforeEach
    void setUp() {
        alice.setId(1);
        bob.setId(2);
        carol.setId(3);
        game.setId(10);
        when(userService.findByUsername("alice")).thenReturn(alice);
    }

    @Test
    void startingAndFinishingAreRecordedOtherChangesAreNot() {
        activityService.playStatusChanged(alice, game, PlayStatus.NOT_YET_PLAYED, PlayStatus.PLAYING);
        activityService.playStatusChanged(alice, game, PlayStatus.PLAYING, PlayStatus.PLAYED);
        activityService.playStatusChanged(alice, game, PlayStatus.PLAYED, PlayStatus.NOT_YET_PLAYED);
        activityService.playStatusChanged(alice, game, PlayStatus.PLAYING, PlayStatus.PLAYING);

        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Activity::getType)
                .containsExactly(ActivityType.STARTED_PLAYING, ActivityType.FINISHED_GAME);
        verify(events, times(2)).publishEvent(any(ActivityService.ActivityRecordedEvent.class));
    }

    @Test
    void recentRepeatsAreSkipped() {
        when(activityRepository.existsByUser_IdAndTypeAndGame_IdAndCreatedAtAfter(
                eq(1), eq(ActivityType.FINISHED_GAME), eq(10), any())).thenReturn(true);

        activityService.playStatusChanged(alice, game, PlayStatus.PLAYING, PlayStatus.PLAYED);

        verify(activityRepository, never()).save(any());
    }

    @Test
    void achievementsMarkedInQuickSuccessionAreMergedIntoOneEvent() {
        com.backend.entity.Achievement first = new com.backend.entity.Achievement();
        first.setName("First");
        com.backend.entity.Achievement second = new com.backend.entity.Achievement();
        second.setName("Second");
        Activity existing = new Activity(alice, ActivityType.ACHIEVEMENT_UNLOCKED, game);
        existing.setDetail("First");
        when(activityRepository.findFirstByUser_IdAndTypeAndGame_IdOrderByIdDesc(1, ActivityType.ACHIEVEMENT_UNLOCKED, 10))
                .thenReturn(java.util.Optional.empty())
                .thenReturn(java.util.Optional.of(existing));

        activityService.achievementUnlocked(alice, game, first);
        activityService.achievementUnlocked(alice, game, second);

        assertThat(existing.getItemCount()).isEqualTo(2);
        assertThat(existing.getDetail()).isNull();
        verify(activityRepository).save(existing);
    }

    @Test
    void emptySyncsAndImportsAreNotRecorded() {
        activityService.librarySynced(alice, 0);
        activityService.steamAchievementsUnlocked(alice, game, 0);

        verify(activityRepository, never()).save(any());
    }

    @Test
    void goalCompletionDoesNotPublishAnEvent() {
        activityService.goalCompleted(alice, game, "Finish Hades");

        verify(activityRepository).save(any());
        verifyNoInteractions(events);
    }

    @Test
    @SuppressWarnings("unchecked")
    void feedIncludesAcceptedFriendsButNotPendingRequests() {
        Friendship accepted = new Friendship(alice, bob);
        accepted.accept();
        Friendship pending = new Friendship(carol, alice);
        when(friendshipRepository.findAllInvolving(1)).thenReturn(List.of(accepted, pending));
        when(activityRepository.findFeed(anyCollection(), isNull(), any(Pageable.class)))
                .thenReturn(List.of());

        ActivityFeedResponse feed = activityService.getFeed("alice", null, 20);

        ArgumentCaptor<Collection<Integer>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(activityRepository).findFeed(ids.capture(), isNull(), any(Pageable.class));
        assertThat(ids.getValue()).containsExactlyInAnyOrder(1, 2);
        assertThat(feed.friendCount()).isEqualTo(1);
        assertThat(feed.nextBeforeId()).isNull();
    }

    @Test
    void feedReportsWhetherThereIsAnotherPage() {
        when(friendshipRepository.findAllInvolving(1)).thenReturn(List.of());
        List<Activity> rows = new ArrayList<>();
        for (int i = 0; i < 3; i++) rows.add(new Activity(alice, ActivityType.GAME_ADDED, game));
        when(activityRepository.findFeed(anyCollection(), any(), any(Pageable.class))).thenReturn(rows);

        ActivityFeedResponse feed = activityService.getFeed("alice", null, 2);

        assertThat(feed.items()).hasSize(2);
        assertThat(feed.items().get(0).mine()).isTrue();
        assertThat(feed.nextBeforeId()).isNotNull();
    }
}
