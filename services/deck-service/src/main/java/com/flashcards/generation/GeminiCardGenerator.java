package com.flashcards.generation;

import com.flashcards.model.TextLimits;
import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.ClientException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.errors.ServerException;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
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

        GenerateContentConfig config = GenerateContentConfig.builder()
                .responseMimeType("application/json")
                .responseJsonSchema(cardsSchema(count))
                // This call's own timeout: whatever is left of the overall budget.
                .httpOptions(HttpOptions.builder().timeout((int) timeout.toMillis()).build())
                .build();

        try {
            GenerateContentResponse response = client.models.generateContent(model, prompt(topic, count), config);
            String text = response.text();
            if (text == null || text.isBlank()) {
                throw new GenerationFailedException("The model returned no text", true);
            }
            return text;
        } catch (ApiException e) {
            throw new GenerationFailedException(
                    "Gemini returned HTTP " + e.code() + ": " + e.message(), isRetryable(e), e);
        } catch (GenAiIOException e) {
            // Network problems and timeouts: the next attempt may well get through.
            throw new GenerationFailedException("Could not reach Gemini: " + e.getMessage(), true, e);
        }
    }

    // Worth retrying: rate limited (429) or a problem on Google's side (5xx). Any
    // other 4xx (a bad request, a bad key) would fail the same way every time.
    static boolean isRetryable(ApiException e) {
        if (e instanceof ServerException) {
            return true;
        }
        if (e instanceof ClientException) {
            return e.code() == 429;
        }
        return e.code() == 429 || e.code() >= 500;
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
