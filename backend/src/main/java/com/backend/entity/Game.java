package com.backend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "games")
public class Game {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    private long externalGameId;
    private String title;
    // Steam store descriptions often exceed VARCHAR(255).
    @Column(columnDefinition = "TEXT")
    private String description;
    private String coverUrl;
    private String releaseDate;
    private String dev;
    private String publisher;

    @ManyToMany
    @JoinTable(
            name = "game_genres",
            joinColumns = @JoinColumn(name = "game_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id")
    )
    private List<Genre> genres = new ArrayList<>();

    @ManyToMany
    @JoinTable(
            name = "game_platforms",
            joinColumns = @JoinColumn(name = "game_id"),
            inverseJoinColumns = @JoinColumn(name = "platform_id")
    )
    private List<Platform> platforms = new ArrayList<>();

    // When the achievement list was last imported from Steam; null = never.
    // Lets games with zero achievements be told apart from un-imported ones.
    @Column(name = "achievements_synced_at")
    private LocalDateTime achievementsSyncedAt;

    // When genres/platforms/release date etc. were last filled from the Steam
    // store; null = only the basics from a library sync so far.
    @Column(name = "details_synced_at")
    private LocalDateTime detailsSyncedAt;

    public Game(String title, String description, String coverUrl, String releaseDate, String dev, String publisher) {
        this.title = title;
        this.description = description;
        this.coverUrl = coverUrl;
        this.releaseDate = releaseDate;
        this.dev = dev;
        this.publisher = publisher;
    }
    public Game() {
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    public String getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(String releaseDate) {
        this.releaseDate = releaseDate;
    }

    public String getDev() {
        return dev;
    }

    public void setDev(String dev) {
        this.dev = dev;
    }

    public String getPublisher() {
        return publisher;
    }

    public void setPublisher(String publisher) {
        this.publisher = publisher;
    }

    public long getExternalGameId() {
        return externalGameId;
    }

    public void setExternalGameId(long externalGameId) {
        this.externalGameId = externalGameId;
    }

    public List<Genre> getGenres() {
        return genres;
    }

    public void setGenres(List<Genre> genres) {
        this.genres = genres;
    }

    public List<Platform> getPlatforms() {
        return platforms;
    }

    public void setPlatforms(List<Platform> platforms) {
        this.platforms = platforms;
    }

    public LocalDateTime getAchievementsSyncedAt() {
        return achievementsSyncedAt;
    }

    public void setAchievementsSyncedAt(LocalDateTime achievementsSyncedAt) {
        this.achievementsSyncedAt = achievementsSyncedAt;
    }

    public LocalDateTime getDetailsSyncedAt() {
        return detailsSyncedAt;
    }

    public void setDetailsSyncedAt(LocalDateTime detailsSyncedAt) {
        this.detailsSyncedAt = detailsSyncedAt;
    }
}
