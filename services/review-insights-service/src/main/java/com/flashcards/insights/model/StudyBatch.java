package com.flashcards.insights.model;

import jakarta.persistence.*;
import java.time.Instant;

// One saved batch of study progress, as received in a StudyProgressSaved event.
// A session's totals are the sum of its batches.
//
// Rows are written by StudyBatchRepository.insertIfNew; this class defines the
// table (created at startup) and is used to read it.
//
// Every read is for one user's sessions, so user_id is indexed.
@Entity
@Table(name = "study_batches", indexes = @Index(name = "idx_study_batches_user_id", columnList = "user_id"))
public class StudyBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Unique: the database itself refuses a second row for the same event, which is
    // what makes a redelivered event harmless (see insertIfNew).
    @Column(name = "event_id", nullable = false, unique = true)
    private String eventId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "deck_id", nullable = false)
    private Long deckId;

    // The deck's name when the batch was saved, carried in the event. Nullable: events
    // from before the publisher added the name have none.
    @Column(name = "deck_name")
    private String deckName;

    @Column(name = "session_id", nullable = false)
    private String sessionId;

    @Column(name = "cards_reviewed", nullable = false)
    private Integer cardsReviewed;

    @Column(name = "cards_flagged", nullable = false)
    private Integer cardsFlagged;

    // When the deck service saved the batch, and when this service received it.
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    public StudyBatch() {
    }

    public Long getId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getDeckId() {
        return deckId;
    }

    public String getDeckName() {
        return deckName;
    }

    public String getSessionId() {
        return sessionId;
    }

    public Integer getCardsReviewed() {
        return cardsReviewed;
    }

    public Integer getCardsFlagged() {
        return cardsFlagged;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
