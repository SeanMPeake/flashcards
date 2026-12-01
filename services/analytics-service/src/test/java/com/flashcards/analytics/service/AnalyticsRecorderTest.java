package com.flashcards.analytics.service;

import com.flashcards.analytics.repository.AnalyticsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

// Unit Test — AnalyticsRecorder counts each event exactly once, in the right hour,
// keeping only a keyed hash of the event id and the date it was processed.
@ExtendWith(MockitoExtension.class)
class AnalyticsRecorderTest {

    private static final String EVENT_ID = "1:11111111-1111-1111-1111-111111111111";

    @Mock
    private AnalyticsRepository repository;

    private final EventHasher hasher = new EventHasher("test-only-analytics-secret-32-bytes!!");

    private AnalyticsRecorder recorder;

    @BeforeEach
    void createRecorder() {
        recorder = new AnalyticsRecorder(repository, hasher);
    }

    @Test
    @DisplayName("A new event is marked as processed (keyed hash, date only), then added to its hour")
    void countsNewEvent() {
        given(repository.markProcessed(eq(hasher.hash(EVENT_ID)), any())).willReturn(1);

        assertTrue(recorder.record(EVENT_ID, 5, 2, Instant.parse("2026-12-01T15:47:44Z")));

        InOrder order = inOrder(repository);
        order.verify(repository).markProcessed(hasher.hash(EVENT_ID), LocalDate.now(ZoneOffset.UTC));
        order.verify(repository).addToHour(Instant.parse("2026-12-01T15:00:00Z"), 5, 2);
    }

    @Test
    @DisplayName("A duplicate is never added to the totals")
    void skipsDuplicate() {
        given(repository.markProcessed(any(), any())).willReturn(0);

        assertFalse(recorder.record(EVENT_ID, 5, 2, Instant.parse("2026-12-01T15:47:44Z")));

        then(repository).should(never()).addToHour(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("Events are bucketed by the start of their hour, in UTC")
    void bucketsByHour() {
        assertEquals(Instant.parse("2026-12-01T15:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T15:00:00Z")));
        assertEquals(Instant.parse("2026-12-01T15:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T15:59:59.999Z")));
        assertEquals(Instant.parse("2026-12-01T16:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T16:00:00.001Z")));
    }
}
