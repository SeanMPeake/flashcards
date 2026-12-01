package com.flashcards.analytics.service;

import com.flashcards.analytics.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

// Adds a study event to the anonymous hourly totals, exactly once.
//
// Delivery is at-least-once, so the same event can arrive twice. Review Insights
// handles that by refusing a second row; Analytics keeps only sums, and a sum can't be
// "un-added", so it must decide before adding. Both steps run in one transaction:
// mark the event as processed, and only if it was new, add it to its hour. If adding
// fails, the mark is rolled back too, so a redelivery can count it cleanly.
@Service
public class AnalyticsRecorder {

    private final AnalyticsRepository repository;
    private final EventHasher hasher;

    public AnalyticsRecorder(AnalyticsRepository repository, EventHasher hasher) {
        this.repository = repository;
        this.hasher = hasher;
    }

    // Returns true if the event was counted, false if it was a duplicate.
    @Transactional
    public boolean record(String eventId, int cardsReviewed, int cardsFlagged, Instant occurredAt) {
        if (repository.markProcessed(hasher.hash(eventId), LocalDate.now(ZoneOffset.UTC)) == 0) {
            return false;
        }
        repository.addToHour(hourStart(occurredAt), cardsReviewed, cardsFlagged);
        return true;
    }

    // The start of the hour (UTC) the event happened in, e.g. 15:47:44Z -> 15:00:00Z.
    static Instant hourStart(Instant occurredAt) {
        return occurredAt.truncatedTo(ChronoUnit.HOURS);
    }
}
