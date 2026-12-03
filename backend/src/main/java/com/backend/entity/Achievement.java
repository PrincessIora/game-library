package com.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "achievements",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"game_id", "api_name"}
        )
)
public class Achievement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(name = "game_id", nullable = false)
    private int gameId;

    @Column(name = "api_name", nullable = false)
    private String apiName;

    private String name;
    @Column(columnDefinition = "TEXT")
    private String description;
    private String iconUrl;
    private String iconGrayUrl;
    private boolean hidden;

    // Share of all Steam players who have it (0-100), refreshed whenever a
    // user's Steam unlocks are imported for the game; null = unknown.
    @Column(name = "global_percent")
    private Double globalPercent;

    public Achievement() {

    }

    public Achievement(int gameId, String name, String description, String icon_url) {
        this.gameId = gameId;
        this.name = name;
        this.description = description;
        this.iconUrl = icon_url;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getGameId() {
        return gameId;
    }

    public void setGameId(int gameId) {
        this.gameId = gameId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIconUrl() {
        return iconUrl;
    }

    public void setIconUrl(String iconUrl) {
        this.iconUrl = iconUrl;
    }

    public String getApiName() {
        return apiName;
    }

    public void setApiName(String apiName) {
        this.apiName = apiName;
    }

    public String getIconGrayUrl() {
        return iconGrayUrl;
    }

    public void setIconGrayUrl(String iconGrayUrl) {
        this.iconGrayUrl = iconGrayUrl;
    }

    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    public Double getGlobalPercent() {
        return globalPercent;
    }

    public void setGlobalPercent(Double globalPercent) {
        this.globalPercent = globalPercent;
    }
}
