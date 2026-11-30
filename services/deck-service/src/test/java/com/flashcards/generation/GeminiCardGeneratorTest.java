package com.flashcards.generation;

import com.google.genai.errors.ClientException;
import com.google.genai.errors.ServerException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

// Unit Test — the parts of GeminiCardGenerator that don't call Google: which provider
// errors are worth retrying, and behaviour with no API key. (The real call was checked
// live against the API.)
class GeminiCardGeneratorTest {

    @Test
    @DisplayName("A rate limit (429) is worth retrying")
    void rateLimitIsRetryable() {
        assertTrue(GeminiCardGenerator.isRetryable(new ClientException(429, "RESOURCE_EXHAUSTED", "quota")));
    }

    @Test
    @DisplayName("A request timeout (408) is worth retrying")
    void requestTimeoutIsRetryable() {
        assertTrue(GeminiCardGenerator.isRetryable(new ClientException(408, "DEADLINE_EXCEEDED", "timeout")));
    }

    @Test
    @DisplayName("A provider error (5xx) is worth retrying")
    void serverErrorIsRetryable() {
        assertTrue(GeminiCardGenerator.isRetryable(new ServerException(503, "UNAVAILABLE", "overloaded")));
    }

    @Test
    @DisplayName("A rejected request or bad key (other 4xx) is not worth retrying")
    void otherClientErrorsAreNotRetryable() {
        assertFalse(GeminiCardGenerator.isRetryable(new ClientException(400, "INVALID_ARGUMENT", "bad request")));
        assertFalse(GeminiCardGenerator.isRetryable(new ClientException(403, "PERMISSION_DENIED", "bad key")));
    }

    @Test
    @DisplayName("With no API key it reports itself unavailable, and a call fails without retrying")
    void noKeyMeansUnavailable() {
        GeminiCardGenerator generator = new GeminiCardGenerator("", "gemini-3.5-flash-lite");

        assertFalse(generator.isAvailable());
        GenerationFailedException e = assertThrows(GenerationFailedException.class,
                () -> generator.generateCardsJson("SQL Basics", 15, Duration.ofSeconds(30)));
        assertFalse(e.isRetryable());
    }
}
