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
import com.backend.service.CollectionService.CollectionNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CollectionServiceTest {

    @Mock
    private CollectionRepository collectionRepository;

    @Mock
    private GameRepository gameRepository;

    @Mock
    private UserService userService;

    @Mock
    private GameService gameService;

    @Mock
    private SteamService steamService;

    @Mock
    private AchievementService achievementService;

    @Mock
    private ActivityService activityService;

    @InjectMocks
    private CollectionService collectionService;

    private User user(int id, String username) {
        User u = new User(username, "secret");
        u.setId(id);
        return u;
    }

    private Game game(int id, long appId, String title) {
        Game g = new Game();
        g.setId(id);
        g.setExternalGameId(appId);
        g.setTitle(title);
        return g;
    }

    private GameDetailsDto details(String name) {
        return new GameDetailsDto(name, "desc", "cover", null, "dev", "pub",
                null, null, null, null, 0);
    }

    @Test
    void getMyCollection_mapsEntriesToResponses() {
        User alice = user(1, "alice");
        Game game = game(10, 620L, "Portal 2");
        game.setCoverUrl("cover.jpg");
        game.setReleaseDate("2011-04-18");
        game.setGenres(List.of(new Genre("Puzzle")));
        game.setPlatforms(List.of(new Platform("Windows")));
        Collection entry = new Collection(alice, game);
        entry.setOwnershipStatus(OwnershipStatus.OWNED);
        entry.setPlayStatus(PlayStatus.PLAYED);
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.findAllByUser_Id(1)).thenReturn(List.of(entry));

        List<CollectionResponse> result = collectionService.getMyCollection("alice");

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.gameId()).isEqualTo(10);
            assertThat(r.steamAppId()).isEqualTo(620L);
            assertThat(r.gameName()).isEqualTo("Portal 2");
            assertThat(r.artworkUrl()).isEqualTo("cover.jpg");
            assertThat(r.releaseDate()).isEqualTo("2011-04-18");
            assertThat(r.genres()).containsExactly("Puzzle");
            assertThat(r.platforms()).containsExactly("Windows");
            assertThat(r.ownershipStatus()).isEqualTo(OwnershipStatus.OWNED);
            assertThat(r.playStatus()).isEqualTo(PlayStatus.PLAYED);
        });
    }

    @Test
    void getMyCollection_throwsWhenUserMissing() {
        when(userService.findByUsername("ghost")).thenReturn(null);

        assertThatThrownBy(() -> collectionService.getMyCollection("ghost"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User not found");
        verifyNoInteractions(collectionRepository);
    }

    @Test
    void searchMyCollection_normalisesBlankFiltersAndSortsByTitleAscByDefault() {
        User alice = user(1, "alice");
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.search(eq(1), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        collectionService.searchMyCollection("alice",
                new CollectionSearchRequest("  portal  ", "   ", "", null, null, null, null));

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(collectionRepository).search(eq(1), eq("portal"), isNull(), isNull(),
                isNull(), isNull(), sort.capture());
        Sort.Order order = sort.getValue().getOrderFor("game.title");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(order.isIgnoreCase()).isTrue();
    }

    @Test
    void searchMyCollection_releaseDateSortPutsNullsLastWithTitleTiebreak() {
        User alice = user(1, "alice");
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.search(eq(1), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        collectionService.searchMyCollection("alice",
                new CollectionSearchRequest(null, "Windows", "RPG",
                        OwnershipStatus.OWNED, PlayStatus.PLAYING, "releaseDate", "DESC"));

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(collectionRepository).search(eq(1), isNull(), eq(OwnershipStatus.OWNED),
                eq(PlayStatus.PLAYING), eq("RPG"), eq("Windows"), sort.capture());
        List<Sort.Order> orders = sort.getValue().toList();
        assertThat(orders).hasSize(2);
        assertThat(orders.get(0).getProperty()).isEqualTo("game.releaseDate");
        assertThat(orders.get(0).getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(orders.get(0).getNullHandling()).isEqualTo(Sort.NullHandling.NULLS_LAST);
        assertThat(orders.get(1).getProperty()).isEqualTo("game.title");
        assertThat(orders.get(1).getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void getFilterOptions_returnsUsersGenresAndPlatforms() {
        when(userService.findByUsername("alice")).thenReturn(user(1, "alice"));
        when(collectionRepository.findGenreNamesByUserId(1)).thenReturn(List.of("RPG"));
        when(collectionRepository.findPlatformNamesByUserId(1)).thenReturn(List.of("Linux"));

        CollectionFilterOptions options = collectionService.getFilterOptions("alice");

        assertThat(options.genres()).containsExactly("RPG");
        assertThat(options.platforms()).containsExactly("Linux");
    }

    @Test
    void addGame_rejectsInvalidAppId() {
        assertThatThrownBy(() -> collectionService.addGame("alice",
                new CollectionRequest(0, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> collectionService.addGame("alice", null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(userService, collectionRepository, gameRepository);
    }

    @Test
    void addGame_existingGame_savesWithDefaultStatusesAndSyncsAchievements() {
        User alice = user(1, "alice");
        Game game = game(10, 620L, "Portal 2");
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(gameRepository.findByExternalGameId(620L)).thenReturn(Optional.of(game));
        when(collectionRepository.existsByUser_IdAndGame_Id(1, 10)).thenReturn(false);
        when(collectionRepository.save(any(Collection.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse response = collectionService.addGame("alice",
                new CollectionRequest(620L, null, null));

        assertThat(response.ownershipStatus()).isEqualTo(OwnershipStatus.WANTED);
        assertThat(response.playStatus()).isEqualTo(PlayStatus.NOT_YET_PLAYED);
        ArgumentCaptor<Collection> saved = ArgumentCaptor.forClass(Collection.class);
        verify(collectionRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(alice);
        assertThat(saved.getValue().getGame()).isSameAs(game);
        verify(achievementService).syncIfNeeded(game);
        verifyNoInteractions(steamService, gameService);
    }

    @Test
    void addGame_usesRequestedStatuses() {
        User alice = user(1, "alice");
        Game game = game(10, 620L, "Portal 2");
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(gameRepository.findByExternalGameId(620L)).thenReturn(Optional.of(game));
        when(collectionRepository.existsByUser_IdAndGame_Id(1, 10)).thenReturn(false);
        when(collectionRepository.save(any(Collection.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse response = collectionService.addGame("alice",
                new CollectionRequest(620L, OwnershipStatus.BORROWED, PlayStatus.PLAYING));

        assertThat(response.ownershipStatus()).isEqualTo(OwnershipStatus.BORROWED);
        assertThat(response.playStatus()).isEqualTo(PlayStatus.PLAYING);
    }

    @Test
    void addGame_importsUnknownGameFromSteam() {
        User alice = user(1, "alice");
        Game imported = game(11, 400L, "Portal");
        GameDetailsDto details = details("Portal");
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(gameRepository.findByExternalGameId(400L)).thenReturn(Optional.empty());
        when(steamService.getGameDetails(400L)).thenReturn(details);
        when(gameService.importSteamGame(400L, details)).thenReturn(imported);
        when(collectionRepository.existsByUser_IdAndGame_Id(1, 11)).thenReturn(false);
        when(collectionRepository.save(any(Collection.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse response = collectionService.addGame("alice",
                new CollectionRequest(400L, null, null));

        assertThat(response.gameId()).isEqualTo(11);
        assertThat(response.gameName()).isEqualTo("Portal");
        verify(achievementService).syncIfNeeded(imported);
    }

    @Test
    void addGame_throwsWhenSteamHasNoDetails() {
        when(userService.findByUsername("alice")).thenReturn(user(1, "alice"));
        when(gameRepository.findByExternalGameId(999L)).thenReturn(Optional.empty());
        when(steamService.getGameDetails(999L)).thenReturn(null);

        assertThatThrownBy(() -> collectionService.addGame("alice",
                new CollectionRequest(999L, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("could not be found on Steam");
        verify(gameService, never()).importSteamGame(anyLong(), any());
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void addGame_rejectsDuplicate() {
        Game game = game(10, 620L, "Portal 2");
        when(userService.findByUsername("alice")).thenReturn(user(1, "alice"));
        when(gameRepository.findByExternalGameId(620L)).thenReturn(Optional.of(game));
        when(collectionRepository.existsByUser_IdAndGame_Id(1, 10)).thenReturn(true);

        assertThatThrownBy(() -> collectionService.addGame("alice",
                new CollectionRequest(620L, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already in your collection");
        verify(collectionRepository, never()).save(any());
        verifyNoInteractions(achievementService);
    }

    @Test
    void updateGame_changesOnlyProvidedStatuses() {
        User alice = user(1, "alice");
        Collection entry = new Collection(alice, game(10, 620L, "Portal 2"));
        entry.setOwnershipStatus(OwnershipStatus.WANTED);
        entry.setPlayStatus(PlayStatus.NOT_YET_PLAYED);
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.findByIdAndUser_Id(5, 1)).thenReturn(Optional.of(entry));
        when(collectionRepository.save(entry)).thenReturn(entry);

        CollectionResponse response = collectionService.updateGame("alice", 5,
                OwnershipStatus.OWNED, null);

        assertThat(response.ownershipStatus()).isEqualTo(OwnershipStatus.OWNED);
        assertThat(response.playStatus()).isEqualTo(PlayStatus.NOT_YET_PLAYED);
    }

    @Test
    void updateGame_cannotTouchAnotherUsersEntry() {
        // Entry 5 belongs to someone else, so the user-scoped lookup finds nothing.
        when(userService.findByUsername("bob")).thenReturn(user(2, "bob"));
        when(collectionRepository.findByIdAndUser_Id(5, 2)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> collectionService.updateGame("bob", 5,
                OwnershipStatus.OWNED, PlayStatus.PLAYED))
                .isInstanceOf(CollectionNotFoundException.class);
        verify(collectionRepository, never()).save(any());
    }

    @Test
    void removeGame_deletesOwnEntry() {
        User alice = user(1, "alice");
        Collection entry = new Collection(alice, game(10, 620L, "Portal 2"));
        when(userService.findByUsername("alice")).thenReturn(alice);
        when(collectionRepository.findByIdAndUser_Id(5, 1)).thenReturn(Optional.of(entry));

        collectionService.removeGame("alice", 5);

        verify(collectionRepository).delete(entry);
    }

    @Test
    void removeGame_cannotDeleteAnotherUsersEntry() {
        when(userService.findByUsername("bob")).thenReturn(user(2, "bob"));
        when(collectionRepository.findByIdAndUser_Id(5, 2)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> collectionService.removeGame("bob", 5))
                .isInstanceOf(CollectionNotFoundException.class);
        verify(collectionRepository, never()).delete(any());
        verify(collectionRepository, never()).findById(anyInt());
    }
}
