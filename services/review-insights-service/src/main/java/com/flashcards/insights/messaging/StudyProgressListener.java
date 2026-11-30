package com.flashcards.insights.messaging;

import com.flashcards.common.events.StudyProgressSaved;
import com.flashcards.insights.repository.StudyBatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.ImmediateRequeueAmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

// Receives StudyProgressSaved events from this service's queue and stores each one.
//
// Delivery is at-least-once, so the same event can arrive more than once; storing is
// idempotent (a repeat of a stored event id is skipped), so a repeat changes nothing.
//
// A message that can't be processed is handled by the kind of failure:
// - Malformed (not readable as the event, or missing required fields): retrying can
//   never fix it, so it is rejected at once and moved to the dead-letter queue.
// - Database unavailable: usually temporary, so it is retried here with growing waits
//   (1s, 2s, 4s, 8s, 10s). If it still fails, it is moved to the dead-letter queue
//   rather than retried forever.
// (At scale: a delayed retry queue that returns parked messages automatically.)
//
// A message is acknowledged, and removed from the queue, only when this method
// returns normally.
@Component
public class StudyProgressListener {

    private static final Logger logger = LoggerFactory.getLogger(StudyProgressListener.class);

    private static final long[] RETRY_DELAYS_MS = {1000, 2000, 4000, 8000, 10000};

    // Tolerant Reader: fields this service doesn't know about are ignored, so the
    // publisher can add fields to the event without breaking this consumer.
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final StudyBatchRepository repository;
    private final long[] retryDelaysMs;

    @Autowired
    public StudyProgressListener(StudyBatchRepository repository) {
        this(repository, RETRY_DELAYS_MS);
    }

    // For tests, which pass zero delays.
    StudyProgressListener(StudyBatchRepository repository, long[] retryDelaysMs) {
        this.repository = repository;
        this.retryDelaysMs = retryDelaysMs;
    }

    @RabbitListener(queues = MessagingConfig.QUEUE)
    public void onMessage(Message message) {
        StudyProgressSaved event = read(message);
        storeWithRetry(event);
    }

    // Reads the event, or rejects the message for good if it isn't a valid one.
    private StudyProgressSaved read(Message message) {
        StudyProgressSaved event;
        try {
            event = jsonMapper.readValue(message.getBody(), StudyProgressSaved.class);
        } catch (JacksonException e) {
            throw malformed("not readable as a StudyProgressSaved event: " + e.getOriginalMessage());
        }
        if (event.eventId() == null || event.eventId().isBlank()
                || event.sessionId() == null || event.occurredAt() == null
                || event.userId() <= 0 || event.deckId() <= 0
                || event.cardsReviewed() < 0 || event.cardsFlagged() < 0) {
            throw malformed("missing or invalid fields");
        }
        return event;
    }

    private AmqpRejectAndDontRequeueException malformed(String reason) {
        logger.warn("Moved a malformed study event to the dead-letter queue: {}", reason);
        return new AmqpRejectAndDontRequeueException("Malformed study event: " + reason);
    }

    private void storeWithRetry(StudyProgressSaved event) {
        for (int attempt = 0; ; attempt++) {
            try {
                int stored = repository.insertIfNew(event.eventId(), event.userId(), event.deckId(),
                        event.sessionId(), event.cardsReviewed(), event.cardsFlagged(),
                        event.occurredAt(), Instant.now());
                if (stored == 0) {
                    logger.info("Skipped duplicate study event {}", event.eventId());
                }
                return;
            } catch (DataAccessException | TransactionException e) {
                // TransactionException: the database couldn't even be reached to start one.
                if (attempt >= retryDelaysMs.length) {
                    logger.error("Could not store study event {} after {} attempts; moved it to the dead-letter queue",
                            event.eventId(), attempt + 1, e);
                    throw new AmqpRejectAndDontRequeueException("Database unavailable", e);
                }
                logger.warn("Could not store study event {} (attempt {}); retrying in {} ms: {}",
                        event.eventId(), attempt + 1, retryDelaysMs[attempt], e.getMessage());
                waitBeforeRetry(retryDelaysMs[attempt]);
            }
        }
    }

    private void waitBeforeRetry(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            // The service is shutting down: put the message back on the queue, so it
            // is processed after the restart rather than parked.
            Thread.currentThread().interrupt();
            throw new ImmediateRequeueAmqpException("Interrupted while waiting to retry", e);
        }
    }
}
