package com.flashcards.generation;

// One card produced by the AI and already validated (non-blank, within the shared
// length limit). Same field names as the rest of the API's cards.
public record GeneratedCard(String frontText, String backText) {
}
