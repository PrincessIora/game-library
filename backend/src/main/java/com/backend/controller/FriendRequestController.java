package com.backend.controller;

import com.backend.dto.FriendRequestsResponse;
import com.backend.dto.SiteFriendDto;
import com.backend.dto.UserSearchResultDto;
import com.backend.service.FriendRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Friends made on this site: user search and friend requests. Authenticated.
// Accepted friends are listed by GET /friends (FriendController).
@RestController
@RequestMapping("/friends")
@CrossOrigin(origins = "*")
public class FriendRequestController {

    private final FriendRequestService requestService;

    public FriendRequestController(FriendRequestService requestService) {
        this.requestService = requestService;
    }

    /** Users to add as friends, matched by username. */
    @GetMapping("/users/search")
    public ResponseEntity<List<UserSearchResultDto>> searchUsers(
            Authentication authentication,
            @RequestParam String q) {
        return ResponseEntity.ok(requestService.searchUsers(authentication.getName(), q));
    }

    /** Pending requests received and sent. */
    @GetMapping("/requests")
    public ResponseEntity<FriendRequestsResponse> listRequests(Authentication authentication) {
        return ResponseEntity.ok(requestService.listRequests(authentication.getName()));
    }

    /** Sends a request to a user (accepts theirs if they already sent one). */
    @PostMapping("/requests/user/{userId}")
    public ResponseEntity<UserSearchResultDto> sendRequest(
            Authentication authentication,
            @PathVariable int userId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.sendRequest(authentication.getName(), userId));
    }

    @PostMapping("/requests/{requestId}/accept")
    public ResponseEntity<SiteFriendDto> accept(
            Authentication authentication,
            @PathVariable int requestId) {
        return ResponseEntity.ok(requestService.accept(authentication.getName(), requestId));
    }

    /** Declines a received request or cancels a sent one. */
    @DeleteMapping("/requests/{requestId}")
    public ResponseEntity<Void> deleteRequest(
            Authentication authentication,
            @PathVariable int requestId) {
        requestService.deleteRequest(authentication.getName(), requestId);
        return ResponseEntity.noContent().build();
    }
}
