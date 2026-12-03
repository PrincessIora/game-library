package com.backend.controller;

import com.backend.dto.ActivityFeedResponse;
import com.backend.service.ActivityService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// The signed-in user's feed: their own events plus their site friends'.
@RestController
@RequestMapping("/activity")
@CrossOrigin(origins = "*")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public ResponseEntity<ActivityFeedResponse> getFeed(
            Authentication authentication,
            @RequestParam(required = false) Integer before,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(
                activityService.getFeed(authentication.getName(), before, limit));
    }
}
