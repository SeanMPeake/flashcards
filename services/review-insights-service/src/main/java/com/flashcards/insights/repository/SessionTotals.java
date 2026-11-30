package com.flashcards.insights.repository;

import java.time.Instant;

// One study session's totals, added up by the database from its batches (see
// StudyBatchRepository.findSessionTotals). Spring Data fills these getters from the
// query's column aliases.
public interface SessionTotals {

    String getSessionId();

    Long getDeckId();

    // The deck's name at the time, carried in the events; null for older events.
    String getDeckName();

    // The first and last batch of the session.
    Instant getStartedAt();

    Instant getEndedAt();

    Long getCardsReviewed();

    Long getCardsFlagged();
}
