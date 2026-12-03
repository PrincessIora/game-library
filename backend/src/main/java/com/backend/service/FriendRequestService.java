package com.backend.service;

import com.backend.dto.FriendRequestDto;
import com.backend.dto.FriendRequestsResponse;
import com.backend.dto.SiteFriendDto;
import com.backend.dto.UserSearchResultDto;
import com.backend.dto.UserSearchResultDto.Relationship;
import com.backend.entity.Friendship;
import com.backend.entity.User;
import com.backend.entity.enums.FriendshipStatus;
import com.backend.repository.FriendshipRepository;
import com.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Friends made on this site: finding users, sending friend requests,
 * accepting, declining and cancelling them.
 */
@Service
public class FriendRequestService {

    private static final int SEARCH_LIMIT = 20;

    private final UserService userService;
    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;

    public FriendRequestService(
            UserService userService,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.friendshipRepository = friendshipRepository;
    }

    /** Users whose username contains the query, excluding the signed-in user. */
    @Transactional(readOnly = true)
    public List<UserSearchResultDto> searchUsers(String username, String query) {
        User me = requireUser(username);
        String term = query == null ? "" : query.trim();
        if (term.isEmpty()) {
            throw new IllegalArgumentException("Enter a username to search for.");
        }

        Map<Integer, Friendship> byOtherUser = friendshipRepository.findAllInvolving(me.getId()).stream()
                .collect(Collectors.toMap(f -> f.otherUser(me.getId()).getId(), Function.identity(), (a, b) -> a));

        return userRepository.findByUsernameContainingIgnoreCase(term).stream()
                .filter(u -> u.getId() != me.getId())
                // Exact match first, then names starting with the term, then the rest.
                .sorted(Comparator
                        .comparingInt((User u) -> rank(u.getUsername(), term))
                        .thenComparing(User::getUsername, String.CASE_INSENSITIVE_ORDER))
                .limit(SEARCH_LIMIT)
                .map(u -> toSearchResult(me, u, byOtherUser.get(u.getId())))
                .toList();
    }

    /** Pending requests the user has received and sent, newest first. */
    @Transactional(readOnly = true)
    public FriendRequestsResponse listRequests(String username) {
        User me = requireUser(username);
        List<Friendship> pending = friendshipRepository.findAllInvolving(me.getId()).stream()
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .sorted(Comparator.comparing(Friendship::getCreatedAt).reversed())
                .toList();

        return new FriendRequestsResponse(
                pending.stream()
                        .filter(f -> f.getAddressee().getId() == me.getId())
                        .map(f -> toRequest(me.getId(), f))
                        .toList(),
                pending.stream()
                        .filter(f -> f.getRequester().getId() == me.getId())
                        .map(f -> toRequest(me.getId(), f))
                        .toList());
    }

    /**
     * Sends a friend request. If the other user already sent one to the
     * signed-in user, that request is accepted instead.
     */
    @Transactional
    public UserSearchResultDto sendRequest(String username, int targetUserId) {
        User me = requireUser(username);
        if (targetUserId == me.getId()) {
            throw new IllegalArgumentException("You can't send a friend request to yourself.");
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("That user doesn't exist."));

        Optional<Friendship> existing = friendshipRepository.findBetween(me.getId(), target.getId());
        if (existing.isPresent()) {
            Friendship f = existing.get();
            if (f.getStatus() == FriendshipStatus.ACCEPTED) {
                throw new IllegalArgumentException("You're already friends with " + target.getUsername() + ".");
            }
            if (f.getRequester().getId() == me.getId()) {
                throw new IllegalArgumentException("You already sent " + target.getUsername() + " a friend request.");
            }
            f.accept();
            return toSearchResult(me, target, f);
        }

        Friendship created = friendshipRepository.save(new Friendship(me, target));
        return toSearchResult(me, target, created);
    }

    /** Accepts a request the signed-in user received. */
    @Transactional
    public SiteFriendDto accept(String username, int requestId) {
        User me = requireUser(username);
        Friendship f = requirePending(requestId);

        if (f.getAddressee().getId() != me.getId()) {
            throw new IllegalArgumentException("Only the person who received a friend request can accept it.");
        }

        f.accept();
        return toSiteFriend(me.getId(), f);
    }

    /** Declines a received request, or cancels a sent one. */
    @Transactional
    public void deleteRequest(String username, int requestId) {
        User me = requireUser(username);
        Friendship f = requirePending(requestId);

        if (f.getAddressee().getId() != me.getId() && f.getRequester().getId() != me.getId()) {
            throw new IllegalArgumentException("That friend request isn't yours.");
        }

        friendshipRepository.delete(f);
    }

    /** Accepted friends, alphabetically. */
    @Transactional(readOnly = true)
    public List<SiteFriendDto> listFriends(int userId) {
        return friendshipRepository.findAllInvolving(userId).stream()
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .map(f -> toSiteFriend(userId, f))
                .sorted(Comparator.comparing(SiteFriendDto::username, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** The accepted friend who has linked this Steam account, if any. */
    @Transactional(readOnly = true)
    public Optional<SiteFriendDto> findFriendBySteamId(int userId, String steamId) {
        return listFriends(userId).stream()
                .filter(f -> steamId.equals(f.steamId()))
                .findFirst();
    }

    // ---------------------------------------------------------------

    private static int rank(String name, String term) {
        if (name.equalsIgnoreCase(term)) return 0;
        if (name.toLowerCase().startsWith(term.toLowerCase())) return 1;
        return 2;
    }

    private static UserSearchResultDto toSearchResult(User me, User other, Friendship f) {
        Relationship relationship;
        Integer requestId = null;

        if (f == null) {
            relationship = Relationship.NONE;
        } else if (f.getStatus() == FriendshipStatus.ACCEPTED) {
            relationship = Relationship.FRIENDS;
        } else {
            requestId = f.getId();
            relationship = f.getRequester().getId() == me.getId()
                    ? Relationship.REQUEST_SENT
                    : Relationship.REQUEST_RECEIVED;
        }

        return new UserSearchResultDto(
                other.getId(), other.getUsername(), other.getSteamId() != null, relationship, requestId);
    }

    private static FriendRequestDto toRequest(int myId, Friendship f) {
        User other = f.otherUser(myId);
        return new FriendRequestDto(f.getId(), other.getId(), other.getUsername(), f.getCreatedAt());
    }

    private static SiteFriendDto toSiteFriend(int myId, Friendship f) {
        User other = f.otherUser(myId);
        return new SiteFriendDto(other.getId(), other.getUsername(), other.getSteamId(), f.getAcceptedAt());
    }

    private Friendship requirePending(int requestId) {
        return friendshipRepository.findById(requestId)
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .orElseThrow(() -> new IllegalArgumentException(
                        "That friend request no longer exists. It may have been accepted or cancelled."));
    }

    private User requireUser(String username) {
        User user = userService.findByUsername(username);
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }
        return user;
    }
}
