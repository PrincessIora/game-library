package com.backend.controller;

import com.backend.dto.DashboardStatsResponse;
import com.backend.service.StatsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// Stats for the signed-in user only (requires auth via SecurityConfig's
// anyRequest().authenticated()).
@RestController
@RequestMapping("/stats")
@CrossOrigin(origins = "*")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardStatsResponse> getDashboard(Authentication authentication) {
        return ResponseEntity.ok(statsService.getDashboard(authentication.getName()));
    }
}
