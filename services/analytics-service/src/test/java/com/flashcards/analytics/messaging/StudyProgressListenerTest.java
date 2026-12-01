package com.flashcards.analytics.messaging;

import com.flashcards.analytics.service.AnalyticsRecorder;
import com.flashcards.analytics.service.EventHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.ImmediateRequeueAmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

// Unit Test — the Analytics listener reads only the fields it needs, counts each event
// once, and handles malformed messages and database failures like Review Insights.
@ExtendWith(MockitoExtension.class)
class StudyProgressListenerTest {

    private static final String EVENT = """
        {"eventId":"1:batch-1","userId":1,"deckId":2,"deckName":"SQL Basics","sessionId":"session-1",
         "cardsReviewed":5,"cardsFlagged":2,"occurredAt":"2026-12-01T15:00:00Z"}
        """;

    @Mock
    private AnalyticsRecorder recorder;

    private StudyProgressListener listener;

    // Three retries with no waiting, so the tests run instantly.
    @BeforeEach
    void createListener() {
        listener = new StudyProgressListener(recorder, new EventHasher("test-only-analytics-secret-32-bytes!!"), new long[] {0, 0, 0});
    }

    private Message message(String json) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        return new Message(json.getBytes(StandardCharsets.UTF_8), properties);
    }

    private void recordReturns(boolean counted) {
        given(recorder.record(anyString(), anyInt(), anyInt(), any())).willReturn(counted);
    }

    @Test
    @DisplayName("Records the event's counts and time; the user id, deck and session are ignored")
    void recordsOnlyTheFieldsItNeeds() {
        recordReturns(true);

        listener.onMessage(message(EVENT));

        then(recorder).should().record("1:batch-1", 5, 2, Instant.parse("2026-12-01T15:00:00Z"));
    }

    @Test
    @DisplayName("A duplicate is skipped without an error, so it is acknowledged")
    void skipsDuplicate() {
        recordReturns(false);

        assertDoesNotThrow(() -> listener.onMessage(message(EVENT)));
    }

    @Test
    @DisplayName("A message that isn't valid JSON goes straight to the dead-letter queue")
    void rejectsUnreadableMessage() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message("not json")));

        then(recorder).should(never()).record(any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("An event without an event id or time goes straight to the dead-letter queue")
    void rejectsEventMissingFields() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"eventId\":\"1:batch-1\",", ""))));
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace(",\"occurredAt\":\"2026-12-01T15:00:00Z\"", ""))));

        then(recorder).should(never()).record(any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("An event with more cards flagged than reviewed goes straight to the dead-letter queue")
    void rejectsMoreFlaggedThanReviewed() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"cardsFlagged\":2", "\"cardsFlagged\":9"))));

        then(recorder).should(never()).record(any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("A database failure is retried, and the event is counted once the database is back")
    void retriesWhileDatabaseIsDown() {
        given(recorder.record(anyString(), anyInt(), anyInt(), any()))
                .willThrow(new CannotCreateTransactionException("database unreachable"))
                .willThrow(new DataAccessResourceFailureException("database unreachable"))
                .willReturn(true);

        assertDoesNotThrow(() -> listener.onMessage(message(EVENT)));

        then(recorder).should(times(3)).record(eq("1:batch-1"), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("If the database stays down, the event goes back on the queue, not to the dead-letter queue")
    void requeuesWhenDatabaseStaysDown() {
        given(recorder.record(anyString(), anyInt(), anyInt(), any()))
                .willThrow(new DataAccessResourceFailureException("database unreachable"));

        assertThrows(ImmediateRequeueAmqpException.class, () -> listener.onMessage(message(EVENT)));

        // The first attempt plus three retries.
        then(recorder).should(times(4)).record(anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("An event the database refuses goes straight to the dead-letter queue")
    void deadLettersEventRefusedByDatabase() {
        given(recorder.record(anyString(), anyInt(), anyInt(), any()))
                .willThrow(new DataIntegrityViolationException("refused"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(EVENT)));

        then(recorder).should(times(1)).record(anyString(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("An event missing its card counts is rejected, not counted as an empty batch")
    void rejectsMissingCounts() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"cardsReviewed\":5,", ""))));

        then(recorder).should(never()).record(any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("An invalid user id or a missing session is rejected, as Review Insights rejects it, though neither is stored")
    void rejectsWhatReviewInsightsRejects() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"userId\":1", "\"userId\":0"))));
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"sessionId\":\"session-1\",", ""))));

        then(recorder).should(never()).record(any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("A transaction error a retry can't fix goes to the dead-letter queue instead of looping")
    void deadLettersPermanentTransactionError() {
        given(recorder.record(anyString(), anyInt(), anyInt(), any()))
                .willThrow(new TransactionSystemException("commit failed"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(EVENT)));

        then(recorder).should(times(1)).record(anyString(), anyInt(), anyInt(), any());
    }
}
