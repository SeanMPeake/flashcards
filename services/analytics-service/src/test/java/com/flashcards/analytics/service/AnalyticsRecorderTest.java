package com.flashcards.analytics.service;

import com.flashcards.analytics.repository.AnalyticsRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

// Unit Test — AnalyticsRecorder counts each event exactly once, in the right hour,
// and keeps only a hash of the event id.
@ExtendWith(MockitoExtension.class)
class AnalyticsRecorderTest {

    private static final String EVENT_ID = "1:11111111-1111-1111-1111-111111111111";

    @Mock
    private AnalyticsRepository repository;

    @InjectMocks
    private AnalyticsRecorder recorder;

    @Test
    @DisplayName("A new event is marked as processed, then added to the totals for its hour")
    void countsNewEvent() {
        given(repository.markProcessed(eq(AnalyticsRecorder.hashOf(EVENT_ID)), any())).willReturn(1);

        assertTrue(recorder.record(EVENT_ID, 5, 2, Instant.parse("2026-12-01T15:47:44Z")));

        InOrder order = inOrder(repository);
        order.verify(repository).markProcessed(eq(AnalyticsRecorder.hashOf(EVENT_ID)), any());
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
    @DisplayName("The hash is stable and 64 hex characters, and doesn't contain the user id")
    void hashHidesUserId() {
        String hash = AnalyticsRecorder.hashOf(EVENT_ID);

        assertEquals(hash, AnalyticsRecorder.hashOf(EVENT_ID), "the same id always gives the same hash");
        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertFalse(hash.contains("1:"), "the user id prefix is not readable from the hash");
        assertNotEquals(hash, AnalyticsRecorder.hashOf("2:11111111-1111-1111-1111-111111111111"),
                "a different event id gives a different hash");
    }

    @Test
    @DisplayName("Events are bucketed by the start of their hour, in UTC")
    void bucketsByHour() {
        assertEquals(Instant.parse("2026-12-01T15:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T15:00:00Z")));
        assertEquals(Instant.parse("2026-12-01T15:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T15:59:59.999Z")));
        assertEquals(Instant.parse("2026-12-01T16:00:00Z"), AnalyticsRecorder.hourStart(Instant.parse("2026-12-01T16:00:00.001Z")));
    }
}
