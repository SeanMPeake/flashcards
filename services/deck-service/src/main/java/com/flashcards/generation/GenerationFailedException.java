package com.flashcards.generation;

// One failed attempt at generating cards. `retryable` says whether trying again could
// help: a timeout, a provider error (5xx), a rate limit (429), a network problem or
// unusable output could all succeed next time; a rejected request or a bad API key
// (other 4xx) would fail the same way every time.
public class GenerationFailedException extends RuntimeException {

    private final boolean retryable;

    public GenerationFailedException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public GenerationFailedException(String message, boolean retryable) {
        this(message, retryable, null);
    }

    public boolean isRetryable() {
        return retryable;
    }
}
