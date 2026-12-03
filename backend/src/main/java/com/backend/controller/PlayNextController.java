package com.backend.controller;

import com.backend.dto.PlayNextResponse;
import com.backend.service.PlayNextService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;

// Suggests an unfinished game from the signed-in user's collection.
@RestController
@RequestMapping("/play-next")
@CrossOrigin(origins = "*")
public class PlayNextController {

    private final PlayNextService playNextService;

    public PlayNextController(PlayNextService playNextService) {
        this.playNextService = playNextService;
    }

    @GetMapping
    public ResponseEntity<PlayNextResponse> suggest(
            Authentication authentication,
            @RequestParam(required = false) Integer maxHours,
            @RequestParam(required = false) String genre,
            @RequestParam(defaultValue = "true") boolean includeStarted,
            @RequestParam(defaultValue = "false") boolean includeWishlist,
            @RequestParam(required = false) List<Integer> exclude) {
        return ResponseEntity.ok(playNextService.suggest(
                authentication.getName(),
                maxHours,
                genre,
                includeStarted,
                includeWishlist,
                exclude == null ? null : new HashSet<>(exclude)));
    }
}
