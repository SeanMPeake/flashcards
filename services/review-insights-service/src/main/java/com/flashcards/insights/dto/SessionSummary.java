package com.flashcards.insights.dto;

import java.time.Instant;

// One study session as returned by GET /api/insights/sessions, e.g.
// {"sessionId":"...","deckId":3,"startedAt":"2026-11-30T15:47:44Z","endedAt":"...",
//  "cardsReviewed":10,"cardsFlagged":3,"flagRate":0.3}
//
// flagRate is cardsFlagged / cardsReviewed (0 to 1, two decimals); the page shows it
// as a percentage. Deck names aren't here: this service only knows deck ids, and the
// browser already has the user's deck list from the deck service.
public record SessionSummary(
        String sessionId,
        long deckId,
        Instant startedAt,
        Instant endedAt,
        long cardsReviewed,
        long cardsFlagged,
        double flagRate) {
}
