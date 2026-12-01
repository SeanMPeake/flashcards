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
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

// Receives StudyProgressSaved events from this service's queue and stores each one.
//
// Delivery is at-least-once, so the same event can arrive more than once; storing is
// idempotent (a repeat of a stored event id is skipped), so a repeat changes nothing.
//
// A message that can't be processed is handled by the kind of failure:
// - Permanent (not readable as the event, invalid fields, or refused by the
//   database, e.g. a value too long for its column): retrying can never fix it, so it
//   is rejected at once and moved to the dead-letter queue.
// - Temporary (the database can't be reached): retried here with growing waits
//   (1s, 2s, 4s, 8s, 10s; about a minute with connection timeouts). If the database
//   is still unreachable, the message is put back on the queue for another round,
//   never parked: a valid event is never lost to an outage, however long.
//
// Limits of the temporary-failure handling (fine here; a production system would
// add more): each round repeats with the same spacing and there is no retry limit,
// so during a long outage the service keeps trying, about once a minute per message,
// until the database returns or someone stops the service. At scale: a delayed retry
// queue with growing delays between rounds (e.g. 1, 5, 30 minutes), a retry limit
// after which the message is parked and someone is alerted, and pausing the
// consumer while the database is down (a circuit breaker) so messages wait
// untouched in the queue, plus monitoring of queue depth.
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

    // Checks the whole event against the contract, then reads it; rejects the message
    // for good if it isn't a valid event.
    private StudyProgressSaved read(Message message) {
        JsonNode json;
        try {
            json = jsonMapper.readTree(message.getBody());
        } catch (JacksonException e) {
            throw malformed("not readable as JSON: " + e.getOriginalMessage());
        }
        String problem = contractProblem(json);
        if (problem != null) {
            throw malformed(problem);
        }
        try {
            return jsonMapper.treeToValue(json, StudyProgressSaved.class);
        } catch (JacksonException e) {
            throw malformed("not readable as a StudyProgressSaved event: " + e.getOriginalMessage());
        }
    }

    // Every field the StudyProgressSaved contract requires, checked on the raw JSON:
    // present and valid, so a missing count is rejected instead of being read as 0.
    // deckName is optional (events from before it was added have none). The same check
    // is in Analytics' listener, so both consumers accept and reject exactly the same
    // events (at scale, a shared, language-neutral schema such as JSON Schema).
    // Returns what's wrong, or null.
    static String contractProblem(JsonNode event) {
        if (!nonBlankString(event.path("eventId"))) return "eventId is missing or blank";
        if (!positiveWholeNumber(event.path("userId"))) return "userId is missing or not a positive whole number";
        if (!positiveWholeNumber(event.path("deckId"))) return "deckId is missing or not a positive whole number";
        if (!nonBlankString(event.path("sessionId"))) return "sessionId is missing or blank";
        if (!nonNegativeWholeNumber(event.path("cardsReviewed"))) return "cardsReviewed is missing or negative";
        if (!nonNegativeWholeNumber(event.path("cardsFlagged"))) return "cardsFlagged is missing or negative";
        if (event.path("cardsFlagged").asLong() > event.path("cardsReviewed").asLong()) return "more cards flagged than reviewed";
        if (!nonBlankString(event.path("occurredAt"))) return "occurredAt is missing";
        return null;
    }

    private static boolean nonBlankString(JsonNode node) {
        return node.isString() && !node.asString().isBlank();
    }

    private static boolean positiveWholeNumber(JsonNode node) {
        return node.isIntegralNumber() && node.asLong() > 0;
    }

    private static boolean nonNegativeWholeNumber(JsonNode node) {
        return node.isIntegralNumber() && node.asLong() >= 0;
    }

    private AmqpRejectAndDontRequeueException malformed(String reason) {
        logger.warn("Moved a malformed study event to the dead-letter queue: {}", reason);
        return new AmqpRejectAndDontRequeueException("Malformed study event: " + reason);
    }

    private void storeWithRetry(StudyProgressSaved event) {
        for (int attempt = 0; ; attempt++) {
            try {
                // deckName may be null (events from before the publisher added it).
                int stored = repository.insertIfNew(event.eventId(), event.userId(), event.deckId(),
                        event.deckName(), event.sessionId(), event.cardsReviewed(), event.cardsFlagged(),
                        event.occurredAt(), Instant.now());
                if (stored == 0) {
                    logger.info("Skipped duplicate study event {}", event.eventId());
                }
                return;
            } catch (DataAccessException | TransactionException e) {
                if (!databaseUnreachable(e)) {
                    logger.warn("Moved study event {} to the dead-letter queue: the database refused it: {}",
                            event.eventId(), e.getMessage());
                    throw new AmqpRejectAndDontRequeueException("Study event refused by the database", e);
                }
                if (attempt >= retryDelaysMs.length) {
                    logger.warn("Database still unreachable after {} attempts; returned study event {} to the queue for another round",
                            attempt + 1, event.eventId());
                    throw new ImmediateRequeueAmqpException("Database unreachable; will try again", e);
                }
                logger.warn("Could not store study event {} (attempt {}); retrying in {} ms: {}",
                        event.eventId(), attempt + 1, retryDelaysMs[attempt], e.getMessage());
                waitBeforeRetry(retryDelaysMs[attempt]);
            }
        }
    }

    // Errors that mean the database couldn't be reached, which a retry can fix. Any
    // other database error means it refused this event, and would refuse it again. Of
    // the transaction errors, only one means "no connection": a transaction that
    // couldn't even start. Others (e.g. one already rolled back) fail the same way on
    // every retry, so they go to the dead-letter queue instead of looping forever.
    private static boolean databaseUnreachable(RuntimeException e) {
        return e instanceof CannotCreateTransactionException
                || e instanceof DataAccessResourceFailureException
                || e instanceof TransientDataAccessException
                || e instanceof RecoverableDataAccessException;
    }

    private void waitBeforeRetry(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            // Rare: nothing in this service interrupts the thread on purpose. (On a
            // normal shutdown Spring waits briefly, then closes the connection, and the
            // unacknowledged message is redelivered later anyway.) Put the message back
            // on the queue rather than park it.
            Thread.currentThread().interrupt();
            throw new ImmediateRequeueAmqpException("Interrupted while waiting to retry", e);
        }
    }
}
