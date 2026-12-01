package com.flashcards.analytics.messaging;

import java.time.Instant;

// The only parts of a StudyProgressSaved event that Analytics reads. The event also
// carries the user id, deck and session, but this service deliberately has no field
// for them (Tolerant Reader: take only what you need), so it can never store who
// studied what. Its totals are anonymous by construction, not just by policy.
record StudyProgressFields(String eventId, int cardsReviewed, int cardsFlagged, Instant occurredAt) {
}
