package com.backend.controller;

import com.backend.dto.FriendAchievementComparisonResponse;
import com.backend.dto.FriendComparisonResponse;
import com.backend.dto.FriendListResponse;
import com.backend.dto.FriendSyncResponse;
import com.backend.service.SteamFriendService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// The signed-in user's Steam friends. Authenticated (not under /api/steam/**).
@RestController
@RequestMapping("/friends")
@CrossOrigin(origins = "*")
public class FriendController {

    private final SteamFriendService friendService;

    public FriendController(SteamFriendService friendService) {
        this.friendService = friendService;
    }

    /** Friends saved by the last sync; does not call Steam. */
    @GetMapping
    public ResponseEntity<FriendListResponse> list(Authentication authentication) {
        return ResponseEntity.ok(friendService.list(authentication.getName()));
    }

    /** Re-reads the friend list from Steam. */
    @PostMapping("/sync")
    public ResponseEntity<FriendSyncResponse> sync(Authentication authentication) {
        return ResponseEntity.ok(friendService.sync(authentication.getName()));
    }

    @GetMapping("/{steamId}/compare")
    public ResponseEntity<FriendComparisonResponse> compare(
            Authentication authentication,
            @PathVariable String steamId) {
        return ResponseEntity.ok(friendService.compare(authentication.getName(), steamId));
    }

    @GetMapping("/{steamId}/games/{appId}/achievements")
    public ResponseEntity<FriendAchievementComparisonResponse> compareAchievements(
            Authentication authentication,
            @PathVariable String steamId,
            @PathVariable long appId) {
        return ResponseEntity.ok(friendService.compareAchievements(authentication.getName(), steamId, appId));
    }
}
