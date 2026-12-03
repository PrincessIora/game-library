package com.backend.repository;

import com.backend.entity.UserAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserAchievementRepository extends JpaRepository<UserAchievement, Integer> {

    Optional<UserAchievement> findByUser_IdAndAchievement_Id(int userId, int achievementId);

    @Query("""
            select ua from UserAchievement ua
            join fetch ua.achievement a
            where ua.user.id = :userId
              and a.gameId = :gameId
            """)
    List<UserAchievement> findForUserAndGame(
            @Param("userId") int userId,
            @Param("gameId") int gameId);

    // ---- Dashboard stats ----

    // Rows of [Integer gameId, Long completedCount]
    @Query("""
            select a.gameId, count(ua) from UserAchievement ua
            join ua.achievement a
            where ua.user.id = :userId and ua.completed = true
            group by a.gameId
            """)
    List<Object[]> countCompletedByGame(@Param("userId") int userId);

    @Query("""
            select ua from UserAchievement ua
            join fetch ua.achievement a
            where ua.user.id = :userId and ua.completed = true
            order by ua.completedAt desc
            """)
    List<UserAchievement> findRecentlyCompleted(@Param("userId") int userId, Pageable pageable);

    @Query("""
            select ua from UserAchievement ua
            join fetch ua.achievement a
            where ua.user.id = :userId and ua.completed = true
              and a.globalPercent is not null
            order by a.globalPercent asc
            """)
    List<UserAchievement> findRarestCompleted(@Param("userId") int userId, Pageable pageable);

    long countByUser_IdAndCompletedTrueAndCompletedAtAfter(int userId, LocalDateTime after);
}
