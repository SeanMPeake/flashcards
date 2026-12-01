package com.flashcards.analytics.service;

import com.flashcards.analytics.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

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

    public AnalyticsRecorder(AnalyticsRepository repository) {
        this.repository = repository;
    }

    // Returns true if the event was counted, false if it was a duplicate.
    @Transactional
    public boolean record(String eventId, int cardsReviewed, int cardsFlagged, Instant occurredAt) {
        if (repository.markProcessed(hashOf(eventId), Instant.now()) == 0) {
            return false;
        }
        repository.addToHour(hourStart(occurredAt), cardsReviewed, cardsFlagged);
        return true;
    }

    // The start of the hour (UTC) the event happened in, e.g. 15:47:44Z -> 15:00:00Z.
    static Instant hourStart(Instant occurredAt) {
        return occurredAt.truncatedTo(ChronoUnit.HOURS);
    }

    // SHA-256 of the event id, as 64 hex characters: the same id always gives the same
    // hash (so duplicates match), and the user id at the start of the event id can't be
    // read back from it.
    public static String hashOf(String eventId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(eventId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // Every Java runtime is required to support SHA-256.
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
