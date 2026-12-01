package com.flashcards.analytics.messaging;

import com.flashcards.analytics.service.AnalyticsRecorder;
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
import org.springframework.transaction.TransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

// Receives study events from this service's queue and adds each one to the anonymous
// hourly totals (see AnalyticsRecorder, which counts each event exactly once).
//
// Failure handling is the same as Review Insights' consumer:
// - Permanent (not readable as the event, invalid fields, or refused by the
//   database): retrying can never fix it, so it is rejected at once and moved to the
//   dead-letter queue.
// - Temporary (the database can't be reached): retried here with growing waits
//   (1s, 2s, 4s, 8s, 10s; about a minute with connection timeouts), then put back on
//   the queue for another round, never parked: a valid event is never lost to an outage.
// Known limits, as there: rounds repeat with the same spacing and there is no retry
// cap (at scale: a delayed retry queue with growing delays, a retry limit plus an
// alert, and pausing the consumer while the database is down).
//
// Logs identify an event only by the start of its hash, never by its id, which
// begins with the user id.
//
// A message is acknowledged, and removed from the queue, only when this method
// returns normally.
@Component
public class StudyProgressListener {

    private static final Logger logger = LoggerFactory.getLogger(StudyProgressListener.class);

    private static final long[] RETRY_DELAYS_MS = {1000, 2000, 4000, 8000, 10000};

    // Tolerant Reader: everything except the four fields Analytics uses is ignored,
    // including the user id (see StudyProgressFields).
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final AnalyticsRecorder recorder;
    private final long[] retryDelaysMs;

    @Autowired
    public StudyProgressListener(AnalyticsRecorder recorder) {
        this(recorder, RETRY_DELAYS_MS);
    }

    // For tests, which pass zero delays.
    StudyProgressListener(AnalyticsRecorder recorder, long[] retryDelaysMs) {
        this.recorder = recorder;
        this.retryDelaysMs = retryDelaysMs;
    }

    @RabbitListener(queues = MessagingConfig.QUEUE)
    public void onMessage(Message message) {
        StudyProgressFields event = read(message);
        recordWithRetry(event);
    }

    // Reads the fields Analytics needs, or rejects the message for good if they aren't valid.
    private StudyProgressFields read(Message message) {
        StudyProgressFields event;
        try {
            event = jsonMapper.readValue(message.getBody(), StudyProgressFields.class);
        } catch (JacksonException e) {
            throw malformed("not readable as a study event: " + e.getOriginalMessage());
        }
        if (event.eventId() == null || event.eventId().isBlank() || event.occurredAt() == null
                || event.cardsReviewed() < 0 || event.cardsFlagged() < 0
                || event.cardsFlagged() > event.cardsReviewed()) {
            throw malformed("missing or invalid fields");
        }
        return event;
    }

    private AmqpRejectAndDontRequeueException malformed(String reason) {
        logger.warn("Moved a malformed study event to the dead-letter queue: {}", reason);
        return new AmqpRejectAndDontRequeueException("Malformed study event: " + reason);
    }

    private void recordWithRetry(StudyProgressFields event) {
        String logId = AnalyticsRecorder.hashOf(event.eventId()).substring(0, 12);
        for (int attempt = 0; ; attempt++) {
            try {
                if (!recorder.record(event.eventId(), event.cardsReviewed(), event.cardsFlagged(), event.occurredAt())) {
                    logger.info("Skipped duplicate study event (hash {}...)", logId);
                }
                return;
            } catch (DataAccessException | TransactionException e) {
                if (!databaseUnreachable(e)) {
                    logger.warn("Moved study event (hash {}...) to the dead-letter queue: the database refused it: {}",
                            logId, e.getMessage());
                    throw new AmqpRejectAndDontRequeueException("Study event refused by the database", e);
                }
                if (attempt >= retryDelaysMs.length) {
                    logger.warn("Database still unreachable after {} attempts; returned study event (hash {}...) to the queue for another round",
                            attempt + 1, logId);
                    throw new ImmediateRequeueAmqpException("Database unreachable; will try again", e);
                }
                logger.warn("Could not record study event (hash {}...) (attempt {}); retrying in {} ms: {}",
                        logId, attempt + 1, retryDelaysMs[attempt], e.getMessage());
                waitBeforeRetry(retryDelaysMs[attempt]);
            }
        }
    }

    // Errors that mean the database couldn't be reached, which a retry can fix. Any
    // other database error means it refused this event, and would refuse it again.
    private static boolean databaseUnreachable(RuntimeException e) {
        return e instanceof TransactionException            // couldn't even start a transaction
                || e instanceof DataAccessResourceFailureException
                || e instanceof TransientDataAccessException
                || e instanceof RecoverableDataAccessException;
    }

    private void waitBeforeRetry(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            // Rare: nothing in this service interrupts the thread on purpose. Put the
            // message back on the queue rather than park it.
            Thread.currentThread().interrupt();
            throw new ImmediateRequeueAmqpException("Interrupted while waiting to retry", e);
        }
    }
}
