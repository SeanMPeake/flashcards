package com.flashcards.generation;

import java.time.Duration;

// Something that asks an AI model for flashcards. The real one calls Gemini
// (GeminiCardGenerator); tests use a fake, so they never call the real API.
//
// It returns the model's raw JSON text without checking it: all checking happens in
// one place, DeckGenerationService, whichever generator is used.
public interface CardGenerator {

    // Whether this generator can be used at all (for Gemini: whether an API key is set).
    boolean isAvailable();

    // Asks for `count` cards on `topic`, giving up after `timeout`. Returns the raw JSON
    // text, expected to look like {"cards":[{"frontText":"...","backText":"..."}, ...]}.
    // Throws GenerationFailedException if the call fails.
    String generateCardsJson(String topic, int count, Duration timeout);
}
