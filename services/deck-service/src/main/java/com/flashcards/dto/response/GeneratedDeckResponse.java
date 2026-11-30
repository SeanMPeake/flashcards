package com.flashcards.dto.response;

import java.util.List;

// A generated starter deck, returned as a draft: nothing is saved until the user
// reviews it in the editor and saves it.
public class GeneratedDeckResponse {

    private String name;
    private String description;
    private List<GeneratedCardResponse> cards;

    public GeneratedDeckResponse() {
    }

    public GeneratedDeckResponse(String name, String description, List<GeneratedCardResponse> cards) {
        this.name = name;
        this.description = description;
        this.cards = cards;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public List<GeneratedCardResponse> getCards() {
        return cards;
    }
}
