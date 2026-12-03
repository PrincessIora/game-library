
package com.backend.controller;

import com.backend.dto.CollectionFilterOptions;
import com.backend.dto.CollectionRequest;
import com.backend.dto.CollectionResponse;
import com.backend.dto.CollectionSearchRequest;
import com.backend.dto.CollectionUpdateRequest;
import com.backend.service.CollectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Validation and service errors are turned into responses by
// com.backend.exception.GlobalExceptionHandler.
@RestController
@RequestMapping("/collections")
@CrossOrigin(origins = "*")
public class CollectionController {

    private final CollectionService collectionService;

    public CollectionController(CollectionService collectionService) {
        this.collectionService = collectionService;
    }

    @GetMapping
    public ResponseEntity<List<CollectionResponse>> getMyCollection(
            Authentication authentication,
            @Valid @ModelAttribute CollectionSearchRequest filters) {

        return ResponseEntity.ok(
                collectionService.searchMyCollection(
                        authentication.getName(), filters));
    }

    @GetMapping("/filters")
    public ResponseEntity<CollectionFilterOptions> getFilterOptions(
            Authentication authentication) {

        return ResponseEntity.ok(
                collectionService.getFilterOptions(authentication.getName()));
    }

    @PostMapping
    public ResponseEntity<CollectionResponse> addGame(
            Authentication authentication,
            @Valid @RequestBody CollectionRequest request) {

        CollectionResponse response =
                collectionService.addGame(authentication.getName(), request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CollectionResponse> updateGame(
            Authentication authentication,
            @PathVariable int id,
            @Valid @RequestBody CollectionUpdateRequest request) {

        return ResponseEntity.ok(
                collectionService.updateGame(
                        authentication.getName(),
                        id,
                        request.ownershipStatus(),
                        request.playStatus()));
    }

    // Body: {"hours": 25} to set your own figure, {"hours": null} to go
    // back to the genre-based estimate.
    @PutMapping("/{id}/hours-to-beat")
    public ResponseEntity<CollectionResponse> setHoursToBeat(
            Authentication authentication,
            @PathVariable int id,
            @RequestBody HoursToBeatRequest request) {
        return ResponseEntity.ok(
                collectionService.setHoursToBeat(
                        authentication.getName(), id, request.hours()));
    }

    public record HoursToBeatRequest(Integer hours) {}

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> removeGame(
            Authentication authentication,
            @PathVariable int id) {

        collectionService.removeGame(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}
