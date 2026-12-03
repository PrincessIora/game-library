package com.backend.repository;

import com.backend.entity.Goal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GoalRepository extends JpaRepository<Goal, Integer> {

    @Query("""
            select g from Goal g
            left join fetch g.game
            where g.user.id = :userId
            order by g.createdAt desc
            """)
    List<Goal> findAllForUser(@Param("userId") int userId);

    Optional<Goal> findByIdAndUser_Id(int id, int userId);

    /** Games the user has an unfinished goal for. */
    @Query("""
            select distinct g.game.id from Goal g
            where g.user.id = :userId and g.completedAt is null and g.game is not null
            """)
    List<Integer> findActiveGoalGameIds(@Param("userId") int userId);
}
