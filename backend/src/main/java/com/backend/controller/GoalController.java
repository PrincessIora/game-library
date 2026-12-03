package com.backend.controller;

import com.backend.dto.GoalRequest;
import com.backend.dto.GoalResponse;
import com.backend.service.GoalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// The signed-in user's own completion goals.
@RestController
@RequestMapping("/goals")
@CrossOrigin(origins = "*")
public class GoalController {

    private final GoalService goalService;

    public GoalController(GoalService goalService) {
        this.goalService = goalService;
    }

    @GetMapping
    public ResponseEntity<List<GoalResponse>> listGoals(Authentication authentication) {
        return ResponseEntity.ok(goalService.listGoals(authentication.getName()));
    }

    @PostMapping
    public ResponseEntity<GoalResponse> createGoal(
            Authentication authentication,
            @Valid @RequestBody GoalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(goalService.createGoal(authentication.getName(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteGoal(
            Authentication authentication,
            @PathVariable int id) {
        goalService.deleteGoal(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
