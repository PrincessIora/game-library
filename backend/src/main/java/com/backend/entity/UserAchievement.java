package com.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// One row per (user, achievement) the user has ever marked.
// Marking incomplete keeps the row but clears completedAt.
@Entity
@Table(
        name = "user_achievements",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_achievement",
                columnNames = {"user_id", "achievement_id"}
        )
)
public class UserAchievement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "achievement_id", nullable = false)
    private Achievement achievement;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    // True when the completion was imported from Steam (completedAt is then
    // Steam's unlock time). Marking it by hand resets this to false.
    @Column(name = "from_steam", nullable = false, columnDefinition = "bit(1) default 0")
    private boolean fromSteam;

    public UserAchievement() {}

    public UserAchievement(User user, Achievement achievement) {
        this.user = user;
        this.achievement = achievement;
    }

    public int getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Achievement getAchievement() {
        return achievement;
    }

    public void setAchievement(Achievement achievement) {
        this.achievement = achievement;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public boolean isFromSteam() {
        return fromSteam;
    }

    public void setFromSteam(boolean fromSteam) {
        this.fromSteam = fromSteam;
    }
}
