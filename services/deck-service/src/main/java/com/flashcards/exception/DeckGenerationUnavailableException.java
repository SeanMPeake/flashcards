package com.flashcards.exception;

// Deck generation couldn't produce a deck this time: no API key is configured, the
// limit of simultaneous generations was reached, or every attempt within the time
// budget failed. Returned as 503 with one message for all of these; the reason is
// logged on the server, not shown to the user.
public class DeckGenerationUnavailableException extends RuntimeException {

    public DeckGenerationUnavailableException(String reason) {
        super(reason);
    }
}
