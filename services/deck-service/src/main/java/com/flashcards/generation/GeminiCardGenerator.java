package com.flashcards.generation;

import com.flashcards.model.TextLimits;
import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.errors.ServerException;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

// Generates flashcards with Google's Gemini API, through Google's official Java library.
//
// The request asks for JSON in an exact shape (structured output): an object with a
// "cards" list of exactly `count` {frontText, backText} items. Google documents that this
// shape is enforced but text lengths are not, so DeckGenerationService still checks
// every response.
//
// Only the chosen topic is sent. On Gemini's free tier, prompts and responses may be
// used to improve Google's products, which is acceptable because nothing about the
// user is in them.
@Component
public class GeminiCardGenerator implements CardGenerator {

    private static final Logger logger = LoggerFactory.getLogger(GeminiCardGenerator.class);

    private final String model;
    private final Client client;   // null when no API key is configured

    public GeminiCardGenerator(@Value("${gemini.api-key:}") String apiKey,
                               @Value("${gemini.model}") String model) {
        this.model = model;
        if (apiKey == null || apiKey.isBlank()) {
            this.client = null;
        } else {
            // attempts(1): the library makes exactly one try per call and never retries
            // on its own, so DeckGenerationService alone decides retries within its
            // 30-second budget (library retries on top would break that budget).
            this.client = Client.builder()
                    .apiKey(apiKey)
                    .httpOptions(HttpOptions.builder()
                            .retryOptions(HttpRetryOptions.builder().attempts(1).build())
                            .build())
                    .build();
        }
    }

    @Override
    public boolean isAvailable() {
        return client != null;
    }

    @Override
    public String generateCardsJson(String topic, int count, Duration timeout) {
        if (client == null) {
            throw new GenerationFailedException("No Gemini API key is configured", false);
        }

        // This call's own timeout: whatever is left of the overall budget, in milliseconds
        // (the library's unit, confirmed in its source). Never below 1: the HTTP client
        // underneath treats 0 as "no timeout at all". DeckGenerationService already
        // refuses to start an attempt with under 2 seconds left; this is a second guard.
        int timeoutMs = (int) Math.max(1, timeout.toMillis());
        GenerateContentConfig config = GenerateContentConfig.builder()
                .responseMimeType("application/json")
                .responseJsonSchema(cardsSchema(count))
                .httpOptions(HttpOptions.builder().timeout(timeoutMs).build())
                .build();

        String text;
        try {
            GenerateContentResponse response = client.models.generateContent(model, prompt(topic, count), config);
            text = response.text();
        } catch (ApiException e) {
            throw new GenerationFailedException(
                    "Gemini returned HTTP " + e.code() + ": " + e.message(), isRetryable(e), e);
        } catch (GenAiIOException e) {
            // Network problems and timeouts: the next attempt may well get through.
            throw new GenerationFailedException("Could not reach Gemini: " + e.getMessage(), true, e);
        } catch (RuntimeException e) {
            // Anything else the library throws. Caught so it can never reach the user as
            // a 400 or 500 carrying the library's internal message: like every failure,
            // it ends as the single 503. Not retried: with an unknown cause, a retry
            // mostly spends free quota. The full error is logged so the cause can be found.
            logger.error("Unexpected error from the Gemini library", e);
            throw new GenerationFailedException("Unexpected error from the Gemini library: " + e, false, e);
        }

        // No text: usually a passing glitch, so worth retrying. Known limit: if Google's
        // safety filter refused the prompt, a retry would likely be refused too (very
        // unlikely for the school subjects offered here).
        if (text == null || text.isBlank()) {
            throw new GenerationFailedException("The model returned no text", true);
        }
        return text;
    }

    // Worth retrying: request timeout (408), rate limited (429), or a problem on
    // Google's side (5xx). Any other 4xx (a bad request, a bad key) would fail the same
    // way every time.
    //
    // Known limit: a 429 can mean a per-minute limit (a short wait may help) or the free
    // tier's daily quota being used up (it won't). Telling them apart would mean parsing
    // Google's error text, which is fragile, so every 429 is retried; the worst case is
    // two wasted retries (about 3 s) before the same 503. A refused request doesn't use quota.
    static boolean isRetryable(ApiException e) {
        if (e instanceof ServerException) {
            return true;
        }
        return e.code() == 408 || e.code() == 429 || e.code() >= 500;
    }

    // Closes the client's connection pool and background threads when the deck service
    // shuts down, instead of leaving them for the JVM to clean up.
    @PreDestroy
    public void close() {
        if (client != null) {
            client.close();
        }
    }

    private static String prompt(String topic, int count) {
        return "Write " + count + " flashcards for a beginner studying \"" + topic + "\". "
                + "Each card has a front (a short question) and a back (a concise answer). "
                + "Keep every front and back under " + TextLimits.MAX_TEXT_LENGTH + " characters, "
                + "ideally under 150. Every question must be different. Use plain text only.";
    }

    // The exact JSON shape requested: {"cards":[{"frontText":"...","backText":"..."}, ...]},
    // using the same field names as the rest of the API (CardResponse, CreateCardRequest)
    // with exactly `count` cards (minItems/maxItems are enforced by Gemini).
    private static Map<String, Object> cardsSchema(int count) {
        Map<String, Object> card = Map.of(
                "type", "object",
                "properties", Map.of(
                        "frontText", Map.of("type", "string"),
                        "backText", Map.of("type", "string")),
                "required", List.of("frontText", "backText"));
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "cards", Map.of(
                                "type", "array",
                                "minItems", count,
                                "maxItems", count,
                                "items", card)),
                "required", List.of("cards"));
    }
}
