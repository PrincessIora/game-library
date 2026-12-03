
package com.backend.entity;

import com.backend.entity.enums.OwnershipStatus;
import com.backend.entity.enums.PlayStatus;
import jakarta.persistence.*;

@Entity
@Table(
        name = "collections",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_collection_user_game",
                columnNames = {"user_id", "game_id"}
        )
)
public class Collection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Enumerated(EnumType.STRING)
    @Column(name = "ownership_status", nullable = false)
    private OwnershipStatus ownershipStatus = OwnershipStatus.WANTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "play_status", nullable = false)
    private PlayStatus playStatus = PlayStatus.NOT_YET_PLAYED;

    public Collection() {}

    public Collection(User user, Game game) {
        this.user = user;
        this.game = game;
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

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public OwnershipStatus getOwnershipStatus() {
        return ownershipStatus;
    }

    public void setOwnershipStatus(OwnershipStatus ownershipStatus) {
        this.ownershipStatus = ownershipStatus;
    }

    public PlayStatus getPlayStatus() {
        return playStatus;
    }

    public void setPlayStatus(PlayStatus playStatus) {
        this.playStatus = playStatus;
    }
}
