package com.backend.controller;

import com.backend.dto.UserAchievementRequest;
import com.backend.dto.UserAchievementResponse;
import com.backend.service.UserAchievementService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Progress for the signed-in user only. Errors are turned into
// responses by com.backend.exception.GlobalExceptionHandler.
@RestController
@RequestMapping("/userAchievements")
@CrossOrigin(origins = "*")
public class UserAchievementController {

    private final UserAchievementService userAchievementService;

    public UserAchievementController(UserAchievementService userAchievementService) {
        this.userAchievementService = userAchievementService;
    }

    @GetMapping("/games/{appId}")
    public ResponseEntity<List<UserAchievementResponse>> getMyProgress(
            Authentication authentication,
            @PathVariable long appId) {

        return ResponseEntity.ok(
                userAchievementService.getMyProgress(authentication.getName(), appId));
    }

    @PutMapping("/games/{appId}")
    public ResponseEntity<UserAchievementResponse> setCompleted(
            Authentication authentication,
            @PathVariable long appId,
            @Valid @RequestBody UserAchievementRequest request) {

        return ResponseEntity.ok(
                userAchievementService.setCompleted(
                        authentication.getName(),
                        appId,
                        request.apiName(),
                        request.completed()));
    }
}
