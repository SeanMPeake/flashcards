package com.flashcards.dto.request;

import jakarta.validation.constraints.NotBlank;

// Body of POST /api/decks/generate: {"topic":"SQL Basics"}. The topic must be one of
// the fixed list (DeckTopics); that is checked by DeckGenerationService.
public class GenerateDeckRequest {

    @NotBlank
    private String topic;

    public GenerateDeckRequest() {
    }

    public GenerateDeckRequest(String topic) {
        this.topic = topic;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }
}
