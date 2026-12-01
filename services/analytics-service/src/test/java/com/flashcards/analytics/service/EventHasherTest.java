package com.flashcards.analytics.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

// Unit Test — EventHasher's keyed hash: stable for duplicates, unreadable, and not
// recomputable without the secret.
class EventHasherTest {

    private static final String SECRET = "test-only-analytics-secret-32-bytes!!";
    private static final String EVENT_ID = "1:11111111-1111-1111-1111-111111111111";

    private final EventHasher hasher = new EventHasher(SECRET);

    @Test
    @DisplayName("The same event id always gives the same value, so duplicates are recognised")
    void stableForDuplicates() {
        assertEquals(hasher.hash(EVENT_ID), hasher.hash(EVENT_ID));
        assertNotEquals(hasher.hash(EVENT_ID), hasher.hash("2:11111111-1111-1111-1111-111111111111"));
    }

    @Test
    @DisplayName("The value is 64 hex characters, with no trace of the user id")
    void hidesTheId() {
        String hash = hasher.hash(EVENT_ID);

        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertFalse(hash.contains("1:"));
    }

    @Test
    @DisplayName("Without the secret it can't be recomputed: it isn't the plain SHA-256, and another key gives another value")
    void needsTheSecret() throws Exception {
        String plainSha256 = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(EVENT_ID.getBytes(StandardCharsets.UTF_8)));

        assertNotEquals(plainSha256, hasher.hash(EVENT_ID));
        assertNotEquals(hasher.hash(EVENT_ID),
                new EventHasher("a-different-secret-also-32-bytes-long!").hash(EVENT_ID));
    }

    @Test
    @DisplayName("A missing or short secret stops the service at startup")
    void rejectsWeakSecret() {
        assertThrows(IllegalStateException.class, () -> new EventHasher(null));
        assertThrows(IllegalStateException.class, () -> new EventHasher("too-short"));
    }
}
