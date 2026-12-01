package com.flashcards.service;

// The text of a card to create, before it has an id or a priority. Owned by the
// service layer, so features that create cards (such as AI deck generation) depend on
// the deck service, never the other way round.
public record NewCard(String frontText, String backText) {
}
