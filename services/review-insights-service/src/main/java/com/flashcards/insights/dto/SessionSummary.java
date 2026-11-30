package com.flashcards.insights.dto;

import java.time.Instant;

// One study session as returned by GET /api/insights/sessions, e.g.
// {"sessionId":"...","deckId":3,"deckName":"SQL Basics","startedAt":"2026-11-30T15:47:44Z",
//  "endedAt":"...","cardsReviewed":10,"cardsFlagged":3,"flagRate":0.3}
//
// deckName is the deck's name when the session happened, carried in the study events,
// so this service never has to ask the deck service (null only for sessions stored
// before the events carried it). flagRate is cardsFlagged / cardsReviewed (0 to 1,
// two decimals); the page shows it as a percentage.
public record SessionSummary(
        String sessionId,
        long deckId,
        String deckName,
        Instant startedAt,
        Instant endedAt,
        long cardsReviewed,
        long cardsFlagged,
        double flagRate) {
}
