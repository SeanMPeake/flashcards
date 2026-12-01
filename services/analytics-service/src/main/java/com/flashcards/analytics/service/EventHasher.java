package com.flashcards.analytics.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

// Turns an event id into the value Analytics keeps for recognising duplicates.
//
// Why a keyed hash (HMAC-SHA256) and not the id, or a plain hash:
// - Event ids begin with the user id ("userId:batchId"), and Analytics stores nothing
//   that identifies a user, so the id itself can't be kept.
// - A plain SHA-256 hash can be recomputed by anyone who has the raw event id (it is
//   stored by Review Insights and in the deck service's outbox), who could then find
//   the matching Analytics record and link it back to a user.
// - An HMAC mixes in a secret key that only Analytics has. The same id still always
//   gives the same value (so duplicates are recognised), but without the key nobody
//   can recompute it from an event id, so Analytics' records can't be linked back.
//
// Known limit: if the key is changed, an event redelivered across the change isn't
// recognised as a duplicate (rare; duplicates arrive within minutes or hours).
@Component
public class EventHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKeySpec key;

    // Fails at startup if the secret is missing or short, rather than running with a
    // weak or empty key.
    public EventHasher(@Value("${analytics.hash-secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "analytics.hash-secret (ANALYTICS_HASH_SECRET) must be set to at least " + MIN_SECRET_BYTES + " bytes");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    // 64 hex characters: equal ids give equal values; the id can't be read back.
    public String hash(String eventId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(eventId.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            // Every Java runtime is required to support HmacSHA256.
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
