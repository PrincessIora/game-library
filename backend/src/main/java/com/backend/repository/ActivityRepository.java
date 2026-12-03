package com.backend.repository;

import com.backend.entity.Activity;
import com.backend.entity.enums.ActivityType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface ActivityRepository extends JpaRepository<Activity, Integer> {

    /** Newest first; beforeId (exclusive) pages backwards, null = from the newest. */
    @Query("""
            select a from Activity a
            join fetch a.user
            left join fetch a.game
            where a.user.id in :userIds
              and (:beforeId is null or a.id < :beforeId)
            order by a.id desc
            """)
    List<Activity> findFeed(
            @Param("userIds") Collection<Integer> userIds,
            @Param("beforeId") Integer beforeId,
            Pageable pageable);

    /** Used to skip repeats, e.g. toggling a play status back and forth. */
    boolean existsByUser_IdAndTypeAndGame_IdAndCreatedAtAfter(
            int userId, ActivityType type, int gameId, Instant after);

    boolean existsByUser_IdAndTypeAndGame_IdAndDetailAndCreatedAtAfter(
            int userId, ActivityType type, int gameId, String detail, Instant after);

    /** The user's latest event of a type for a game, if any. */
    java.util.Optional<Activity> findFirstByUser_IdAndTypeAndGame_IdOrderByIdDesc(
            int userId, ActivityType type, int gameId);

    /** Distinct games with a given event since a time, e.g. games finished. */
    @Query("""
            select count(distinct a.game.id) from Activity a
            where a.user.id = :userId and a.type = :type and a.createdAt >= :since
            """)
    long countDistinctGamesSince(
            @Param("userId") int userId,
            @Param("type") ActivityType type,
            @Param("since") Instant since);
}
