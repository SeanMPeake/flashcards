package com.flashcards.generation;

import com.flashcards.service.NewCard;
import com.flashcards.dto.response.CardResponse;
import com.flashcards.dto.response.DeckResponse;
import com.flashcards.exception.DeckGenerationUnavailableException;
import com.flashcards.service.DeckService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

// Unit Test — DeckGenerationService with a fake generator (never the real AI API):
// topic check, validation of the model's output, retries, the time budget, the limit
// on simultaneous generations, and saving the result as the user's deck.
class DeckGenerationServiceTest {

    private static final Long USER = 1L;
    private static final String TOPIC = "SQL Basics";
    private static final long[] NO_WAIT = {0, 0};

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    // Stands in for saving: hands back a saved deck built from whatever it was given.
    private final DeckService deckService = mock(DeckService.class);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void saveReturnsTheDeck() {
        given(deckService.createDeckWithCards(any(), any(), any(), any())).willAnswer(inv -> {
            List<NewCard> cards = inv.getArgument(3);
            List<CardResponse> saved = new ArrayList<>();
            for (int i = 0; i < cards.size(); i++) {
                saved.add(new CardResponse((long) i + 1, cards.get(i).frontText(), cards.get(i).backText(), i + 1));
            }
            return new DeckResponse(9L, inv.getArgument(1), inv.getArgument(2), Instant.now(), Instant.now(),
                    saved.size(), saved);
        });
    }

    // A stand-in for the AI: answers each call with the next scripted response (text,
    // or an exception), and records how many calls it got and the timeout of each.
    private static class FakeGenerator implements CardGenerator {
        private final Deque<Supplier<String>> responses = new ArrayDeque<>();
        private final List<Duration> timeouts = new ArrayList<>();
        boolean available = true;

        FakeGenerator then(String json) {
            responses.add(() -> json);
            return this;
        }

        FakeGenerator thenFail(boolean retryable) {
            responses.add(() -> { throw new GenerationFailedException("provider error", retryable); });
            return this;
        }

        FakeGenerator thenSupply(Supplier<String> response) {
            responses.add(response);
            return this;
        }

        int calls() {
            return timeouts.size();
        }

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public String generateCardsJson(String topic, int count, Duration timeout) {
            timeouts.add(timeout);
            Supplier<String> next = responses.size() > 1 ? responses.poll() : responses.peek();
            return next.get();
        }
    }

    // JSON in the requested shape with `count` distinct cards; `edit` can break one card.
    private static String cardsJson(int count, String frontOfCard0, String backOfCard0) {
        StringBuilder json = new StringBuilder("{\"cards\":[");
        for (int i = 0; i < count; i++) {
            String front = i == 0 && frontOfCard0 != null ? frontOfCard0 : "Question " + i + "?";
            String back = i == 0 && backOfCard0 != null ? backOfCard0 : "Answer " + i;
            json.append(i > 0 ? "," : "")
                    .append("{\"frontText\":\"").append(front).append("\",\"backText\":\"").append(back).append("\"}");
        }
        return json.append("]}").toString();
    }

    private static String validCards() {
        return cardsJson(DeckGenerationService.CARD_COUNT, null, null);
    }

    private DeckGenerationService service(FakeGenerator generator) {
        return new DeckGenerationService(generator, deckService, jsonMapper, 3, Duration.ofSeconds(30), Duration.ZERO, NO_WAIT);
    }

    @Test
    @DisplayName("Saves 15 validated cards as the user's deck, marked as generated, and returns it")
    @SuppressWarnings("unchecked")
    void savesGeneratedDeckForUser() {
        FakeGenerator generator = new FakeGenerator().then(validCards());

        DeckResponse deck = service(generator).generate(USER, TOPIC);

        ArgumentCaptor<List<NewCard>> cards = ArgumentCaptor.forClass(List.class);
        then(deckService).should().createDeckWithCards(eq(USER), eq("SQL Basics (generated)"),
                eq("SQL Basics starter deck generated by AI. Edit it anytime in Build/Edit Decks."), cards.capture());
        assertEquals(15, cards.getValue().size());
        assertEquals(new NewCard("Question 0?", "Answer 0"), cards.getValue().get(0));

        // The saved deck is what the caller gets back.
        assertEquals(9L, deck.getId());
        assertEquals(15, deck.getCards().size());
        assertEquals(1, generator.calls());
    }

    @Test
    @DisplayName("If saving the generated deck fails, the caller gets the standard 'unavailable' error, not an internal one")
    void saveFailureBecomesUnavailable() {
        FakeGenerator generator = new FakeGenerator().then(validCards());
        willThrow(new IllegalStateException("database unreachable"))
                .given(deckService).createDeckWithCards(any(), any(), any(), any());

        assertThrows(DeckGenerationUnavailableException.class, () -> service(generator).generate(USER, TOPIC));
    }

    @Test
    @DisplayName("When generation fails, nothing is saved")
    void savesNothingWhenGenerationFails() {
        FakeGenerator generator = new FakeGenerator().thenFail(false);

        assertThrows(DeckGenerationUnavailableException.class, () -> service(generator).generate(USER, TOPIC));
        then(deckService).should(never()).createDeckWithCards(any(), any(), any(), any());
    }

    @Test
    @DisplayName("A topic not on the list is rejected without calling the AI")
    void rejectsUnknownTopic() {
        FakeGenerator generator = new FakeGenerator().then(validCards());

        assertThrows(IllegalArgumentException.class, () -> service(generator).generate(USER, "Anything I type"));
        assertEquals(0, generator.calls());
    }

    @Test
    @DisplayName("With no AI configured, generation is unavailable without calling it")
    void unavailableWithoutProvider() {
        FakeGenerator generator = new FakeGenerator().then(validCards());
        generator.available = false;

        assertThrows(DeckGenerationUnavailableException.class, () -> service(generator).generate(USER, TOPIC));
        assertEquals(0, generator.calls());
    }

    @Test
    @DisplayName("Unusable output (not JSON) is retried, and a good second answer is returned")
    void retriesInvalidJson() {
        FakeGenerator generator = new FakeGenerator().then("not json").then(validCards());

        assertEquals(15, service(generator).generate(USER, TOPIC).getCards().size());
        assertEquals(2, generator.calls());
    }

    @Test
    @DisplayName("Output that is never right fails after the first attempt plus 2 retries")
    void givesUpAfterTwoRetries() {
        FakeGenerator generator = new FakeGenerator().then(cardsJson(14, null, null));   // one short, every time

        assertThrows(DeckGenerationUnavailableException.class, () -> service(generator).generate(USER, TOPIC));
        assertEquals(3, generator.calls());
    }

    @Test
    @DisplayName("A failure retrying can't fix (e.g. a rejected request) is not retried")
    void doesNotRetryPermanentFailure() {
        FakeGenerator generator = new FakeGenerator().thenFail(false);

        assertThrows(DeckGenerationUnavailableException.class, () -> service(generator).generate(USER, TOPIC));
        assertEquals(1, generator.calls());
    }

    @Test
    @DisplayName("A provider error worth retrying is retried")
    void retriesProviderError() {
        FakeGenerator generator = new FakeGenerator().thenFail(true).then(validCards());

        assertEquals(15, service(generator).generate(USER, TOPIC).getCards().size());
        assertEquals(2, generator.calls());
    }

    @Test
    @DisplayName("A card over the 255-character limit makes the attempt fail and retry")
    void retriesTooLongCard() {
        FakeGenerator generator = new FakeGenerator().then(cardsJson(15, null, "x".repeat(256))).then(validCards());

        service(generator).generate(USER, TOPIC);
        assertEquals(2, generator.calls());
    }

    @Test
    @DisplayName("A blank front or back makes the attempt fail and retry")
    void retriesBlankCard() {
        FakeGenerator generator = new FakeGenerator().then(cardsJson(15, null, "   ")).then(validCards());

        service(generator).generate(USER, TOPIC);
        assertEquals(2, generator.calls());
    }

    @Test
    @DisplayName("A repeated question (ignoring case) leaves fewer than 15 cards, so the attempt is retried")
    void retriesDuplicateQuestion() {
        FakeGenerator generator = new FakeGenerator().then(cardsJson(15, "QUESTION 1?", null)).then(validCards());

        service(generator).generate(USER, TOPIC);
        assertEquals(2, generator.calls());
    }

    @Test
    @DisplayName("Each attempt gets only the time left in the budget")
    void attemptsShareOneBudget() {
        // The first attempt takes a little time (as a real call would) before failing,
        // so the retry must get correspondingly less of the budget.
        FakeGenerator generator = new FakeGenerator().thenSupply(() -> {
            sleepQuietly(20);
            throw new GenerationFailedException("timed out", true);
        }).then(validCards());
        DeckGenerationService service = new DeckGenerationService(generator, deckService, jsonMapper, 3, Duration.ofSeconds(30), Duration.ZERO, NO_WAIT);

        service.generate(USER, TOPIC);

        Duration first = generator.timeouts.get(0);
        Duration second = generator.timeouts.get(1);
        assertTrue(first.compareTo(Duration.ofSeconds(30)) <= 0, "first attempt never gets more than the budget");
        assertTrue(second.compareTo(first) < 0, "a retry gets less time than the attempt before it");
    }

    @Test
    @DisplayName("Once the budget has run out, no further attempt is made")
    void stopsWhenBudgetRunsOut() {
        FakeGenerator generator = new FakeGenerator().thenSupply(() -> {
            sleepQuietly(150);   // longer than the whole budget below
            throw new GenerationFailedException("timed out", true);
        });
        DeckGenerationService service = new DeckGenerationService(generator, deckService, jsonMapper, 3, Duration.ofMillis(100), Duration.ZERO, NO_WAIT);

        assertThrows(DeckGenerationUnavailableException.class, () -> service.generate(USER, TOPIC));
        assertEquals(1, generator.calls());
    }

    @Test
    @DisplayName("No attempt starts with less than the minimum attempt time left")
    void noAttemptWithTooLittleTimeLeft() {
        // Budget 300 ms, minimum 200 ms: the first attempt takes 150 ms and fails, leaving
        // about 150 ms, which is under the minimum, so no retry is started.
        FakeGenerator generator = new FakeGenerator().thenSupply(() -> {
            sleepQuietly(150);
            throw new GenerationFailedException("timed out", true);
        }).then(validCards());
        DeckGenerationService service = new DeckGenerationService(
                generator, deckService, jsonMapper, 3, Duration.ofMillis(300), Duration.ofMillis(200), NO_WAIT);

        assertThrows(DeckGenerationUnavailableException.class, () -> service.generate(USER, TOPIC));
        assertEquals(1, generator.calls());
        assertTrue(generator.timeouts.get(0).compareTo(Duration.ofMillis(200)) >= 0,
                "an attempt that does start always gets at least the minimum");
    }

    @Test
    @DisplayName("When all slots are busy, another generation is turned away at once (bulkhead)")
    void bulkheadTurnsAwayExtraRequest() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        FakeGenerator generator = new FakeGenerator().thenSupply(() -> {
            started.countDown();
            awaitQuietly(release);
            return validCards();
        });
        DeckGenerationService service = new DeckGenerationService(generator, deckService, jsonMapper, 1, Duration.ofSeconds(30), Duration.ZERO, NO_WAIT);

        // The first generation takes the only slot and waits inside the "AI call".
        CompletableFuture<DeckResponse> first = CompletableFuture.supplyAsync(() -> service.generate(USER, TOPIC));
        assertTrue(started.await(5, TimeUnit.SECONDS));

        // A second one is turned away immediately, without waiting or calling the AI.
        assertThrows(DeckGenerationUnavailableException.class, () -> service.generate(USER, TOPIC));
        assertEquals(1, generator.calls());

        // The first still finishes normally, and its slot is given back.
        release.countDown();
        assertEquals(15, first.get(5, TimeUnit.SECONDS).getCards().size());
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
