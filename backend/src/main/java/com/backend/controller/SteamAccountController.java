package com.backend.controller;

import com.backend.dto.SteamAccountRequest;
import com.backend.dto.SteamAchievementImportResponse;
import com.backend.dto.SteamGameStatsResponse;
import com.backend.dto.SteamPlayerSummaryDto;
import com.backend.dto.SteamSyncResponse;
import com.backend.dto.SteamSyncStatusResponse;
import com.backend.service.SteamAccountService;
import com.backend.service.SteamPlayerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// The signed-in user's linked Steam account. Deliberately not under
// /api/steam/**, which SecurityConfig leaves public for GET requests.
@RestController
@RequestMapping("/steam-account")
@CrossOrigin(origins = "*")
public class SteamAccountController {

    private final SteamAccountService steamAccountService;
    private final SteamPlayerService steamPlayerService;

    public SteamAccountController(
            SteamAccountService steamAccountService,
            SteamPlayerService steamPlayerService) {
        this.steamAccountService = steamAccountService;
        this.steamPlayerService = steamPlayerService;
    }

    /** 204 No Content when no Steam account is linked. */
    @GetMapping
    public ResponseEntity<SteamPlayerSummaryDto> getAccount(Authentication authentication) {
        return steamAccountService.getAccount(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    public ResponseEntity<SteamPlayerSummaryDto> link(
            Authentication authentication,
            @Valid @RequestBody SteamAccountRequest request) {
        return ResponseEntity.ok(steamAccountService.link(authentication.getName(), request.profile()));
    }

    @DeleteMapping
    public ResponseEntity<Void> unlink(Authentication authentication) {
        steamAccountService.unlink(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sync")
    public ResponseEntity<SteamSyncResponse> sync(Authentication authentication) {
        return ResponseEntity.ok(steamAccountService.sync(authentication.getName()));
    }

    /** Imports the user's Steam unlocks for one game (POST: it writes completions). */
    @PostMapping("/games/{appId}/achievements/import")
    public ResponseEntity<SteamAchievementImportResponse> importAchievements(
            Authentication authentication,
            @PathVariable long appId) {
        return ResponseEntity.ok(steamPlayerService.importAchievements(authentication.getName(), appId));
    }

    @GetMapping("/games/{appId}/stats")
    public ResponseEntity<SteamGameStatsResponse> getStats(
            Authentication authentication,
            @PathVariable long appId) {
        return ResponseEntity.ok(steamPlayerService.getStats(authentication.getName(), appId));
    }

    @GetMapping("/sync/status")
    public ResponseEntity<SteamSyncStatusResponse> status(Authentication authentication) {
        return ResponseEntity.ok(steamAccountService.status(authentication.getName()));
    }
}
