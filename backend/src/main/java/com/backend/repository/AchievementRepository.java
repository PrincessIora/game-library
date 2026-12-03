package com.backend.repository;

import com.backend.entity.Achievement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface  AchievementRepository extends JpaRepository<Achievement, Integer> {


    Optional<Achievement> findByNameIgnoreCase(String name);

    Optional<Achievement> findByGameIdAndApiName(
            int gameId, String apiName
    );

    List<Achievement> findByGameId(int gameId);

    long countByGameId(int gameId);

    List<Achievement> findByNameContainingIgnoreCase(String name);

    // Rows of [Integer gameId, Long count]
    @Query("""
            select a.gameId, count(a) from Achievement a
            where a.gameId in :gameIds
            group by a.gameId
            """)
    List<Object[]> countByGameIds(@Param("gameIds") Collection<Integer> gameIds);
}
