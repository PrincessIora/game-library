package com.backend.service;

import com.backend.dto.CollectionResponse;
import com.backend.dto.PlayNextResponse;
import com.backend.entity.Collection;
import com.backend.entity.Game;
import com.backend.entity.Genre;
import com.backend.entity.User;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import com.backend.repository.CollectionRepository;
import com.backend.repository.GoalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlayNextServiceTest {

    @Mock private CollectionRepository collectionRepository;
    @Mock private GoalRepository goalRepository;
    @Mock private CollectionService collectionService;
    @Mock private UserService userService;

    private PlayNextService service;
    private final User alice = new User("alice", "pw");
    private final List<Collection> entries = new ArrayList<>();
    private int nextGameId = 1;

    @BeforeEach
    void setUp() {
        alice.setId(7);
        service = new PlayNextService(collectionRepository, goalRepository, collectionService,
                userService, new Random(42));
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.findAllWithGameByUserId(7)).thenReturn(entries);
        when(goalRepository.findActiveGoalGameIds(7)).thenReturn(List.of());
        // Echo the game title back so tests can tell which entry was picked.
        when(collectionService.toResponse(any())).thenAnswer(inv -> {
            Collection c = inv.getArgument(0);
            return new CollectionResponse(c.getId(), c.getGame().getId(), 0, c.getGame().getTitle(),
                    null, null, List.of(), List.of(), c.getOwnershipStatus(), c.getPlayStatus(),
                    null, null, null, null);
        });
    }

    private Collection add(String title, PlayStatus play, OwnershipStatus own, String... genres) {
        Game game = new Game();
        game.setId(nextGameId++);
        game.setTitle(title);
        game.setGenres(Arrays.stream(genres).map(Genre::new).toList());
        Collection c = new Collection(alice, game);
        c.setPlayStatus(play);
        c.setOwnershipStatus(own);
        entries.add(c);
        return c;
    }

    private PlayNextResponse suggest(Integer maxHours, String genre, boolean started, boolean wishlist) {
        return service.suggest("alice", maxHours, genre, started, wishlist, Set.of());
    }

    private static List<String> titles(PlayNextResponse r) {
        List<String> all = new ArrayList<>();
        if (r.pick() != null) all.add(r.pick().game().gameName());
        r.alternatives().forEach(s -> all.add(s.game().gameName()));
        return all;
    }

    @Test
    void neverSuggestsFinishedOrWishlistGamesByDefault() {
        add("Done", PlayStatus.PLAYED, OwnershipStatus.OWNED, "Action");
        add("Wanted", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.WANTED, "Action");
        add("Backlog", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Action");

        PlayNextResponse r = suggest(null, null, true, false);

        assertThat(r.candidateCount()).isEqualTo(1);
        assertThat(titles(r)).containsExactly("Backlog");
    }

    @Test
    void filtersCanIncludeWishlistAndExcludeStartedGames() {
        add("Wanted", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.WANTED, "Action");
        add("Started", PlayStatus.PLAYING, OwnershipStatus.OWNED, "Action");

        assertThat(titles(suggest(null, null, false, true))).containsExactly("Wanted");
    }

    @Test
    void maxHoursUsesTimeLeftAndKeepsGamesWithNoEstimate() {
        add("Long RPG", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "RPG");       // 40 h
        add("Short", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Indie");        // 8 h
        add("Unknown", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED);               // no genres
        Collection nearlyDone = add("Nearly done RPG", PlayStatus.PLAYING, OwnershipStatus.OWNED, "RPG");
        nearlyDone.setPlaytimeMinutes(38 * 60);                                          // 2 h left

        assertThat(titles(suggest(10, null, true, false)))
                .containsExactlyInAnyOrder("Short", "Unknown", "Nearly done RPG");
    }

    @Test
    void genreFilterIgnoresCase() {
        add("Racer", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Racing");
        add("Shooter", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Action");

        assertThat(titles(suggest(null, "racing", true, false))).containsExactly("Racer");
    }

    @Test
    void explainsWhyAGameWasPicked() {
        Collection c = add("Started", PlayStatus.PLAYING, OwnershipStatus.OWNED, "Indie");
        when(goalRepository.findActiveGoalGameIds(7)).thenReturn(List.of(c.getGame().getId()));

        List<String> reasons = suggest(null, null, true, false).pick().reasons();

        assertThat(reasons).contains(
                "You've already started it",
                "You have a goal for it",
                "Indie is one of your favourite genres",
                "About 8 hours to beat");
    }

    @Test
    void returnsAPickAndUpToThreeDistinctAlternatives() {
        for (int i = 0; i < 6; i++) {
            add("Game " + i, PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Action");
        }

        PlayNextResponse r = suggest(null, null, true, false);

        assertThat(r.alternatives()).hasSize(PlayNextService.ALTERNATIVES);
        assertThat(titles(r)).doesNotHaveDuplicates();
    }

    @Test
    void startsOverWhenEveryMatchWasExcluded() {
        Collection only = add("Only", PlayStatus.NOT_YET_PLAYED, OwnershipStatus.OWNED, "Action");

        PlayNextResponse r = service.suggest("alice", null, null, true, false, Set.of(only.getId()));

        assertThat(r.cycled()).isTrue();
        assertThat(titles(r)).containsExactly("Only");
    }

    @Test
    void emptyWhenNothingMatches() {
        add("Done", PlayStatus.PLAYED, OwnershipStatus.OWNED, "Action");

        PlayNextResponse r = suggest(null, null, true, false);

        assertThat(r.pick()).isNull();
        assertThat(r.candidateCount()).isZero();
    }

    @Test
    void rejectsZeroHours() {
        assertThatThrownBy(() -> suggest(0, null, true, false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
