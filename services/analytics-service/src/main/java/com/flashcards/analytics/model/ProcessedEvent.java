package com.flashcards.analytics.model;

import jakarta.persistence.*;
import java.time.LocalDate;

// An event that has already been added to the totals, so a redelivered copy is skipped
// (see AnalyticsRecorder).
//
// Only a keyed hash of the event id is kept, never the id (see EventHasher for why).
//
// Only the date it was processed is kept, not the exact time: a precise timestamp next
// to each event could be matched against Review Insights' timestamps for the same
// event, linking the two. The date is all that pruning needs. (Exact times for
// troubleshooting are in the service's logs, which are separate and short-lived.)
//
// At scale: prune rows older than a few days (duplicates arrive within minutes or
// hours), so the table doesn't grow forever.
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {

    @Id
    @Column(name = "event_hash", length = 64)
    private String eventHash;

    @Column(name = "processed_on", nullable = false)
    private LocalDate processedOn;

    public ProcessedEvent() {
    }

    public String getEventHash() {
        return eventHash;
    }

    public LocalDate getProcessedOn() {
        return processedOn;
    }
}
