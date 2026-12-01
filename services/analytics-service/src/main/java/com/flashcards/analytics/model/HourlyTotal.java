package com.flashcards.analytics.model;

import jakarta.persistence.*;
import java.time.Instant;

// Study activity across all users in one hour: running totals, with nothing about
// who studied. Daily totals, peak hours and all-time totals are all sums of these.
//
// hourStart is the start of the hour in UTC (e.g. 2026-12-01T15:00:00Z); the page
// converts it to the viewer's own time zone.
@Entity
@Table(name = "hourly_totals")
public class HourlyTotal {

    @Id
    @Column(name = "hour_start")
    private Instant hourStart;

    @Column(name = "cards_reviewed", nullable = false)
    private long cardsReviewed;

    @Column(name = "cards_flagged", nullable = false)
    private long cardsFlagged;

    // Saved study batches in this hour.
    @Column(nullable = false)
    private long batches;

    public HourlyTotal() {
    }

    public Instant getHourStart() {
        return hourStart;
    }

    public long getCardsReviewed() {
        return cardsReviewed;
    }

    public long getCardsFlagged() {
        return cardsFlagged;
    }

    public long getBatches() {
        return batches;
    }
}
