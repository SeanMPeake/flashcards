package com.flashcards.controller;

import com.flashcards.dto.request.GenerateDeckRequest;
import com.flashcards.dto.response.GeneratedDeckResponse;
import com.flashcards.generation.DeckGenerationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// AI starter decks. Both endpoints sit under /api/, so JwtAuthFilter requires a login.
// Generation returns a draft and saves nothing; the user reviews it in the editor.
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

    // POST /api/decks/generate {"topic":"SQL Basics"}: a draft deck of 15 cards.
    @PostMapping
    public GeneratedDeckResponse generate(@Valid @RequestBody GenerateDeckRequest request) {
        return generationService.generate(request.getTopic());
    }
}
