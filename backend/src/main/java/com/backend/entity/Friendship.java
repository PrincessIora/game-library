package com.backend.entity;

import com.backend.entity.enums.FriendshipStatus;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * A friendship between two users of this site. It starts as a PENDING
 * request from requester to addressee and becomes ACCEPTED when the
 * addressee accepts. Declining or cancelling deletes the row.
 * One row per pair: the service checks both directions before creating one.
 */
@Entity
@Table(
        name = "friendships",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_friendship_requester_addressee",
                columnNames = {"requester_id", "addressee_id"}))
public class Friendship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "addressee_id", nullable = false)
    private User addressee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FriendshipStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    // When the request was accepted; null while pending.
    private Instant acceptedAt;

    protected Friendship() {}

    public Friendship(User requester, User addressee) {
        this.requester = requester;
        this.addressee = addressee;
        this.status = FriendshipStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void accept() {
        this.status = FriendshipStatus.ACCEPTED;
        this.acceptedAt = Instant.now();
    }

    /** The user on the other side of this friendship from userId. */
    public User otherUser(int userId) {
        return requester.getId() == userId ? addressee : requester;
    }

    public int getId() { return id; }
    public User getRequester() { return requester; }
    public User getAddressee() { return addressee; }
    public FriendshipStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
}
