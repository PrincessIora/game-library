package com.backend.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * One Steam friend of a user, as of the user's last "Sync Steam friends".
 * Profile fields are a snapshot so the friends page loads without calling
 * Steam; they refresh on every sync.
 */
@Entity
@Table(
        name = "steam_friends",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_steam_friend_user_steam_id",
                columnNames = {"user_id", "steam_id"}))
public class SteamFriend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "steam_id", nullable = false, length = 20)
    private String steamId;

    private String personaName;
    private String avatarUrl;
    private String profileUrl;
    private boolean publicProfile;

    // When the two accounts became friends on Steam; null if Steam didn't say.
    private Instant friendSince;

    @Column(nullable = false)
    private Instant syncedAt;

    protected SteamFriend() {}

    public SteamFriend(User user, String steamId) {
        this.user = user;
        this.steamId = steamId;
    }

    public int getId() { return id; }
    public User getUser() { return user; }
    public String getSteamId() { return steamId; }

    public String getPersonaName() { return personaName; }
    public void setPersonaName(String personaName) { this.personaName = personaName; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getProfileUrl() { return profileUrl; }
    public void setProfileUrl(String profileUrl) { this.profileUrl = profileUrl; }

    public boolean isPublicProfile() { return publicProfile; }
    public void setPublicProfile(boolean publicProfile) { this.publicProfile = publicProfile; }

    public Instant getFriendSince() { return friendSince; }
    public void setFriendSince(Instant friendSince) { this.friendSince = friendSince; }

    public Instant getSyncedAt() { return syncedAt; }
    public void setSyncedAt(Instant syncedAt) { this.syncedAt = syncedAt; }
}
