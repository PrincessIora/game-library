package com.backend.entity;

import com.backend.entity.enums.ActivityType;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * One event in a user's activity feed. Friends (accepted site friendships)
 * see each other's events. Rows are written by ActivityService only.
 */
@Entity
@Table(
        name = "activities",
        indexes = @Index(name = "idx_activity_user_created", columnList = "user_id, created_at"))
public class Activity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ActivityType type;

    // The game it's about; null for events like LIBRARY_SYNCED.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id")
    private Game game;

    // Extra text, e.g. an achievement or goal name.
    private String detail;

    private String iconUrl;

    // How many things it covers, e.g. games imported; null = one.
    @Column(name = "item_count")
    private Integer itemCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Activity() {}

    public Activity(User user, ActivityType type, Game game) {
        this.user = user;
        this.type = type;
        this.game = game;
        this.createdAt = Instant.now();
    }

    public int getId() { return id; }
    public User getUser() { return user; }
    public ActivityType getType() { return type; }
    public Game getGame() { return game; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public String getIconUrl() { return iconUrl; }
    public void setIconUrl(String iconUrl) { this.iconUrl = iconUrl; }
    public Integer getItemCount() { return itemCount; }
    public void setItemCount(Integer itemCount) { this.itemCount = itemCount; }
    public Instant getCreatedAt() { return createdAt; }
}
