package com.flashcards.generation;

import com.flashcards.service.NewCard;
import com.flashcards.dto.response.DeckResponse;
import com.flashcards.exception.DeckGenerationUnavailableException;
import com.flashcards.model.TextLimits;
import com.flashcards.service.DeckService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;

// Generates a starter deck for a topic with an AI model and saves it as the user's own
// deck, ready to study straight away (it stays fully editable). All the rules that protect the rest of the deck service from a slow or
// unreliable AI provider live here, using standard failure-containment patterns:
//
// - Bulkhead: at most 3 generations run at once across the whole service. A 4th is
//   turned away immediately rather than queued, so a slow provider can tie up at most
//   3 of the service's request threads; studying and editing keep working for everyone.
// - Time budget: the user waits at most 30 seconds in all. Each attempt gets whatever
//   time is left, so retries never stretch the wait, and no attempt starts with less
//   than 2 seconds left (see MIN_ATTEMPT).
// - Retries: up to 2 more attempts, after 1 s and 2 s plus up to 30% random jitter, for
//   failures that may pass (timeouts, provider errors, rate limits, unusable output);
//   never for ones that would fail the same way again (a rejected request, a bad key).
// - Validation: the model's output is checked before anyone sees it: exactly 15 cards,
//   each with a non-blank front and back within the shared 255-character limit, and no
//   repeated questions. Anything else counts as a failed attempt.
//
// Any failure, including an unexpected error from the AI library or a failure saving
// the deck, ends as one 503 with one message, so no internal detail ever reaches the
// user; the reason is logged.
//
// Not built: a circuit breaker that stops calling the provider for a while after
// repeated failures.
@Service
public class DeckGenerationService {

    private static final Logger logger = LoggerFactory.getLogger(DeckGenerationService.class);

    public static final int CARD_COUNT = 15;

    static final int MAX_CONCURRENT = 3;
    static final Duration BUDGET = Duration.ofSeconds(30);
    static final long[] RETRY_DELAYS_MS = {1000, 2000};

    // An attempt isn't started with less than this left of the budget. Generating 15
    // cards takes a few seconds, so a shorter attempt can't succeed and would only spend
    // free quota. It also guarantees every attempt gets a real timeout: one that rounded
    // down to 0 ms would mean "no timeout at all" to the HTTP client underneath, and a
    // stalled call could then hold one of the bulkhead's slots forever.
    static final Duration MIN_ATTEMPT = Duration.ofSeconds(2);

    private final CardGenerator generator;
    private final DeckService deckService;
    private final JsonMapper jsonMapper;
    private final int maxConcurrent;
    private final Semaphore slots;
    private final Duration budget;
    private final Duration minAttempt;
    private final long[] retryDelaysMs;

    @Autowired
    public DeckGenerationService(CardGenerator generator, DeckService deckService, JsonMapper jsonMapper) {
        this(generator, deckService, jsonMapper, MAX_CONCURRENT, BUDGET, MIN_ATTEMPT, RETRY_DELAYS_MS);
    }

    // For tests, which use a fake generator, short budgets and no waiting.
    DeckGenerationService(CardGenerator generator, DeckService deckService, JsonMapper jsonMapper,
                          int maxConcurrent, Duration budget, Duration minAttempt, long[] retryDelaysMs) {
        this.generator = generator;
        this.deckService = deckService;
        this.jsonMapper = jsonMapper;
        this.maxConcurrent = maxConcurrent;
        this.slots = new Semaphore(maxConcurrent);
        this.budget = budget;
        this.minAttempt = minAttempt;
        this.retryDelaysMs = retryDelaysMs;
    }

    public List<String> topics() {
        return DeckTopics.TOPICS;
    }

    // Generates the cards, then saves them as a new deck owned by this user.
    public DeckResponse generate(Long userId, String topic) {
        if (!DeckTopics.TOPICS.contains(topic)) {
            // Through the existing handler: 400 with this message.
            throw new IllegalArgumentException("topic must be one of the listed topics");
        }
        if (!generator.isAvailable()) {
            throw unavailable("no AI provider is configured (GEMINI_API_KEY is not set)");
        }
        if (!slots.tryAcquire()) {
            throw unavailable("the limit of " + maxConcurrent + " simultaneous generations was reached");
        }
        List<NewCard> cards;
        try {
            cards = generateWithRetries(topic);
        } finally {
            slots.release();
        }

        // Saved only now, after the AI call has finished and its output passed validation,
        // in its own short transaction. The AI call itself never runs inside a database
        // transaction: holding a database connection for seconds while waiting on the
        // provider could exhaust the connection pool under load.
        // A failure while saving (e.g. the database is unreachable) ends like every other
        // failure: the same 503, with the cause logged, never a 500 or an internal message.
        try {
            return deckService.createDeckWithCards(userId, deckName(topic), description(topic), cards);
        } catch (RuntimeException e) {
            logger.error("A generated deck could not be saved", e);
            throw new DeckGenerationUnavailableException("the generated deck could not be saved");
        }
    }

    // Marked as generated, so it's clear in the deck list (and next to any hand-made deck
    // on the same subject); the user can rename it like any deck.
    static String deckName(String topic) {
        return topic + " (generated)";
    }

    static String description(String topic) {
        return topic + " starter deck generated by AI. Edit it anytime in Build/Edit Decks.";
    }

    // The budget is measured with System.nanoTime(), Java's clock for elapsed time, which
    // only moves forward. The wall clock (Instant.now()) can jump if the system corrects
    // its time, which would stretch or shrink the budget mid-generation.
    private List<NewCard> generateWithRetries(String topic) {
        long deadline = System.nanoTime() + budget.toNanos();
        for (int attempt = 0; ; attempt++) {
            Duration remaining = Duration.ofNanos(deadline - System.nanoTime());
            if (remaining.compareTo(minAttempt) < 0) {
                throw unavailable("too little of the " + budget.toSeconds() + " s budget left for another attempt");
            }

            GenerationFailedException failure;
            try {
                return validate(generator.generateCardsJson(topic, CARD_COUNT, remaining));
            } catch (GenerationFailedException e) {
                failure = e;
            }

            if (!failure.isRetryable() || attempt >= retryDelaysMs.length) {
                throw unavailable("attempt " + (attempt + 1) + " failed: " + failure.getMessage());
            }
            long wait = withJitter(retryDelaysMs[attempt]);
            if (System.nanoTime() + Duration.ofMillis(wait).toNanos() > deadline) {
                throw unavailable("no time left in the budget to retry after: " + failure.getMessage());
            }
            logger.warn("Deck generation attempt {} failed, retrying in {} ms: {}",
                    attempt + 1, wait, failure.getMessage());
            sleep(wait);
        }
    }

    // Turns the model's JSON text into cards, or throws a retryable failure if it isn't
    // exactly what was asked for.
    List<NewCard> validate(String json) {
        JsonNode cards;
        try {
            cards = jsonMapper.readTree(json).path("cards");
        } catch (JacksonException e) {
            throw invalid("the output is not valid JSON");
        }
        if (!cards.isArray() || cards.size() != CARD_COUNT) {
            throw invalid("expected " + CARD_COUNT + " cards, got " + (cards.isArray() ? cards.size() : "none"));
        }

        List<NewCard> result = new ArrayList<>();
        Set<String> seenFronts = new HashSet<>();
        for (JsonNode card : cards) {
            String front = card.path("frontText").asString("").strip();
            String back = card.path("backText").asString("").strip();
            if (front.isEmpty() || back.isEmpty()) {
                throw invalid("a card has a blank front or back");
            }
            if (front.length() > TextLimits.MAX_TEXT_LENGTH || back.length() > TextLimits.MAX_TEXT_LENGTH) {
                throw invalid("a card is over the " + TextLimits.MAX_TEXT_LENGTH + "-character limit");
            }
            // Repeated questions (ignoring case) are dropped; with exactly 15 required,
            // any repeat makes the attempt fail.
            if (seenFronts.add(front.toLowerCase(Locale.ROOT))) {
                result.add(new NewCard(front, back));
            }
        }
        if (result.size() != CARD_COUNT) {
            throw invalid("repeated questions left " + result.size() + " distinct cards");
        }
        return result;
    }

    private static GenerationFailedException invalid(String reason) {
        return new GenerationFailedException("unusable output: " + reason, true);
    }

    private static DeckGenerationUnavailableException unavailable(String reason) {
        logger.warn("Deck generation unavailable: {}", reason);
        return new DeckGenerationUnavailableException(reason);
    }

    // Up to 30% extra, random, so many clients don't retry in lockstep.
    private static long withJitter(long delayMs) {
        return delayMs + (long) (ThreadLocalRandom.current().nextDouble() * delayMs * 0.3);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable("interrupted while waiting to retry");
        }
    }
}
