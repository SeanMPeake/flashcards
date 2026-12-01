package com.flashcards.insights.messaging;

import com.flashcards.insights.repository.StudyBatchRepository;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

// Unit Test — StudyProgressListener stores each study event once, and handles
// malformed messages and database failures differently.
@ExtendWith(MockitoExtension.class)
class StudyProgressListenerTest {

    private static final String EVENT = """
        {"eventId":"1:batch-1","userId":1,"deckId":2,"sessionId":"session-1",
         "cardsReviewed":5,"cardsFlagged":2,"occurredAt":"2026-11-30T15:00:00Z","deckName":"Java Basics"}
        """;

    @Mock
    private StudyBatchRepository repository;

    private StudyProgressListener listener;

    // Three retries with no waiting, so the tests run instantly.
    @BeforeEach
    void createListener() {
        listener = new StudyProgressListener(repository, new long[] {0, 0, 0});
    }

    private Message message(String json) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        return new Message(json.getBytes(StandardCharsets.UTF_8), properties);
    }

    private void storeReturns(int rows) {
        given(repository.insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any()))
                .willReturn(rows);
    }

    @Test
    @DisplayName("Stores a study event with all its fields")
    void storesEvent() {
        storeReturns(1);

        listener.onMessage(message(EVENT));

        then(repository).should().insertIfNew(eq("1:batch-1"), eq(1L), eq(2L), eq("Java Basics"), eq("session-1"),
                eq(5), eq(2), eq(Instant.parse("2026-11-30T15:00:00Z")), any(Instant.class));
    }

    @Test
    @DisplayName("An event from before deckName was added is still stored, with no name")
    void storesEventWithoutDeckName() {
        storeReturns(1);

        listener.onMessage(message(EVENT.replace(",\"deckName\":\"Java Basics\"", "")));

        then(repository).should().insertIfNew(eq("1:batch-1"), eq(1L), eq(2L), isNull(), eq("session-1"),
                eq(5), eq(2), any(), any());
    }

    @Test
    @DisplayName("A repeat of an event already stored is skipped without an error, so it is acknowledged")
    void skipsDuplicate() {
        storeReturns(0);

        assertDoesNotThrow(() -> listener.onMessage(message(EVENT)));
    }

    @Test
    @DisplayName("Fields it doesn't know about are ignored (Tolerant Reader)")
    void ignoresUnknownFields() {
        storeReturns(1);

        listener.onMessage(message(EVENT.replace("\"cardsFlagged\":2,", "\"cardsFlagged\":2,\"addedLater\":\"x\",")));

        then(repository).should().insertIfNew(eq("1:batch-1"), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(),
                any(), any());
    }

    @Test
    @DisplayName("A message that isn't valid JSON goes straight to the dead-letter queue, with no retries")
    void rejectsUnreadableMessage() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message("not json")));

        then(repository).should(never()).insertIfNew(any(), anyLong(), anyLong(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("An event missing a required field goes straight to the dead-letter queue")
    void rejectsEventMissingFields() {
        String noEventId = EVENT.replace("\"eventId\":\"1:batch-1\",", "");

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(noEventId)));

        then(repository).should(never()).insertIfNew(any(), anyLong(), anyLong(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("A database failure is retried, and the event is stored once the database is back")
    void retriesWhileDatabaseIsDown() {
        given(repository.insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any()))
                .willThrow(new CannotCreateTransactionException("database unreachable"))
                .willThrow(new DataAccessResourceFailureException("database unreachable"))
                .willReturn(1);

        assertDoesNotThrow(() -> listener.onMessage(message(EVENT)));

        then(repository).should(times(3))
                .insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("If the database stays down, the event goes back on the queue for another round, not to the dead-letter queue")
    void requeuesWhenDatabaseStaysDown() {
        given(repository.insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any()))
                .willThrow(new DataAccessResourceFailureException("database unreachable"));

        assertThrows(ImmediateRequeueAmqpException.class, () -> listener.onMessage(message(EVENT)));

        // The first attempt plus three retries.
        then(repository).should(times(4))
                .insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("An event the database refuses goes straight to the dead-letter queue, with no retries")
    void deadLettersEventRefusedByDatabase() {
        given(repository.insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any()))
                .willThrow(new DataIntegrityViolationException("value too long for type character varying(255)"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(EVENT)));

        then(repository).should(times(1))
                .insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("An event with more cards flagged than reviewed goes straight to the dead-letter queue")
    void rejectsMoreFlaggedThanReviewed() {
        String impossible = EVENT.replace("\"cardsFlagged\":2", "\"cardsFlagged\":9");

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(impossible)));

        then(repository).should(never()).insertIfNew(any(), anyLong(), anyLong(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("An event missing its card counts is rejected, not stored as an empty batch")
    void rejectsMissingCounts() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> listener.onMessage(message(EVENT.replace("\"cardsReviewed\":5,", ""))));

        then(repository).should(never()).insertIfNew(any(), anyLong(), anyLong(), any(), any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("A transaction error a retry can't fix goes to the dead-letter queue instead of looping")
    void deadLettersPermanentTransactionError() {
        given(repository.insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any()))
                .willThrow(new TransactionSystemException("commit failed"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message(EVENT)));

        then(repository).should(times(1))
                .insertIfNew(anyString(), anyLong(), anyLong(), any(), anyString(), anyInt(), anyInt(), any(), any());
    }
}
