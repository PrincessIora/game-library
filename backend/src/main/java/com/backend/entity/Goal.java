package com.backend.entity;

import com.backend.entity.enums.GoalType;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A completion goal the user set for themselves. Progress is worked out
 * from their collection, achievements and activity (see GoalService);
 * completedAt is stamped the first time the target is reached.
 */
@Entity
@Table(name = "goals")
public class Goal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private GoalType type;

    // Only for FINISH_GAME / GAME_ACHIEVEMENTS.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id")
    private Game game;

    // A count, or a percentage for GAME_ACHIEVEMENTS.
    @Column(nullable = false)
    private int target;

    // Optional; null = no deadline.
    private LocalDate deadline;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected Goal() {}

    public Goal(User user, GoalType type, Game game, int target, LocalDate deadline) {
        this.user = user;
        this.type = type;
        this.game = game;
        this.target = target;
        this.deadline = deadline;
        this.createdAt = Instant.now();
    }

    public int getId() { return id; }
    public User getUser() { return user; }
    public GoalType getType() { return type; }
    public Game getGame() { return game; }
    public int getTarget() { return target; }
    public LocalDate getDeadline() { return deadline; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
