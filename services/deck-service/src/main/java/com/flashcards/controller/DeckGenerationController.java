package com.flashcards.controller;

import com.flashcards.common.security.AuthenticatedUser;
import com.flashcards.dto.request.GenerateDeckRequest;
import com.flashcards.dto.response.DeckResponse;
import com.flashcards.generation.DeckGenerationService;
import com.flashcards.security.JwtAuthFilter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// AI starter decks. Both endpoints sit under /api/, so JwtAuthFilter requires a login;
// @RequestAttribute reads the logged-in user it attached to the request.
@RestController
@RequestMapping("/api/decks/generate")
public class DeckGenerationController {

    private final DeckGenerationService generationService;

    public DeckGenerationController(DeckGenerationService generationService) {
        this.generationService = generationService;
    }

    // GET /api/decks/generate/topics: the subjects a deck can be generated for.
    @GetMapping("/topics")
    public List<String> topics() {
        return generationService.topics();
    }

    // POST /api/decks/generate {"topic":"SQL Basics"}: generates 15 cards and saves them
    // as a new deck for this user. 201 with the saved deck, like POST /api/decks.
    @PostMapping
    public ResponseEntity<DeckResponse> generate(
            @RequestAttribute(JwtAuthFilter.AUTHENTICATED_USER) AuthenticatedUser user,
            @Valid @RequestBody GenerateDeckRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(generationService.generate(user.userId(), request.getTopic()));
    }
}
