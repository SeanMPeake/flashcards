package com.flashcards.analytics.model;

import jakarta.persistence.*;
import java.time.Instant;

// An event that has already been added to the totals, so a redelivered copy is skipped
// (see AnalyticsRecorder).
//
// Only a SHA-256 hash of the event id is kept, never the id itself: event ids start
// with the user id ("userId:batchId"), and Analytics stores nothing that identifies a
// user. Equal ids give equal hashes, so duplicates are still recognised.
//
// At scale: prune rows older than a few days (duplicates arrive within minutes or
// hours), so the table doesn't grow forever.
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {

    @Id
    @Column(name = "event_hash", length = 64)
    private String eventHash;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    public ProcessedEvent() {
    }

    public String getEventHash() {
        return eventHash;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
