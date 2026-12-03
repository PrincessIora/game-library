package com.backend.repository;

import com.backend.entity.Collection;
import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface  CollectionRepository extends JpaRepository<Collection, Integer> {
    List<Collection> findAllByUser_Id(int userId);
    Optional<Collection> findByIdAndUser_Id(int id, int userId);
    boolean existsByUser_IdAndGame_Id(int userId, int gameId);

    Optional<Collection> findByUser_IdAndGame_Id(int userId, int gameId);

    Optional<Collection> findByUser_IdAndGame_ExternalGameId(int userId, long steamAppId);

    // Every entry for a user with its game, for the play-next picker.
    @Query("""
            select c from Collection c
            join fetch c.game
            where c.user.id = :userId
            """)
    List<Collection> findAllWithGameByUserId(@Param("userId") int userId);
    List<Collection> findByUserId(int id);
    List<Collection> findByPlayStatus(PlayStatus playStatus);
    List<Collection> findByOwnershipStatus(OwnershipStatus ownershipStatus);

    // Every filter is optional: a null parameter disables that condition,
    // so any combination of filters can be applied in a single query.
    @Query("""
            select c from Collection c
            join fetch c.game game
            where c.user.id = :userId
              and (:search is null
                   or lower(game.title) like lower(concat('%', :search, '%')))
              and (:ownershipStatus is null or c.ownershipStatus = :ownershipStatus)
              and (:playStatus is null or c.playStatus = :playStatus)
              and (:genre is null or exists (
                   select 1 from game.genres g where lower(g.name) = lower(:genre)))
              and (:platform is null or exists (
                   select 1 from game.platforms p where lower(p.name) = lower(:platform)))
            """)
    List<Collection> search(
            @Param("userId") int userId,
            @Param("search") String search,
            @Param("ownershipStatus") OwnershipStatus ownershipStatus,
            @Param("playStatus") PlayStatus playStatus,
            @Param("genre") String genre,
            @Param("platform") String platform,
            Sort sort);

    @Query("""
            select distinct g.name from Collection c
            join c.game game join game.genres g
            where c.user.id = :userId
            order by g.name
            """)
    List<String> findGenreNamesByUserId(@Param("userId") int userId);

    @Query("""
            select distinct p.name from Collection c
            join c.game game join game.platforms p
            where c.user.id = :userId
            order by p.name
            """)
    List<String> findPlatformNamesByUserId(@Param("userId") int userId);

    // ---- Dashboard stats ----

    @Query("select c.game from Collection c where c.user.id = :userId")
    List<com.backend.entity.Game> findGamesByUserId(@Param("userId") int userId);

    // Rows of [PlayStatus, Long]
    @Query("""
            select c.playStatus, count(c) from Collection c
            where c.user.id = :userId
            group by c.playStatus
            """)
    List<Object[]> countByPlayStatus(@Param("userId") int userId);

    // Rows of [OwnershipStatus, Long]
    @Query("""
            select c.ownershipStatus, count(c) from Collection c
            where c.user.id = :userId
            group by c.ownershipStatus
            """)
    List<Object[]> countByOwnershipStatus(@Param("userId") int userId);

    // Rows of [String genre, Long], most common first
    @Query("""
            select g.name, count(c) from Collection c
            join c.game game join game.genres g
            where c.user.id = :userId
            group by g.name
            order by count(c) desc, g.name
            """)
    List<Object[]> countByGenre(@Param("userId") int userId);

    // Games in this user's collection still waiting on Steam store details
    // or their achievement list (see SteamEnrichmentService).
    @Query("""
            select c.game.id from Collection c
            where c.user.id = :userId
              and (c.game.detailsSyncedAt is null
                   or c.game.achievementsSyncedAt is null)
            """)
    List<Integer> findGameIdsNeedingSync(@Param("userId") int userId);

    // Steam app IDs of every game in this user's collection.
    @Query("select c.game.externalGameId from Collection c where c.user.id = :userId")
    List<Long> findSteamAppIdsByUserId(@Param("userId") int userId);
}
