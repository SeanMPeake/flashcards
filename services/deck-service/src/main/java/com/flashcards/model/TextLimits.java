package com.flashcards.model;

// The one length limit for deck and card text, used everywhere so nothing can
// disagree: the database columns (Card, Deck), the request checks (a clear 400
// instead of a database error), and the AI deck generator's validation. The browser
// enforces the same limit with maxlength="255" on the editor's fields.
public final class TextLimits {

    // Characters allowed in a card's front or back, and in a deck's name or description.
    public static final int MAX_TEXT_LENGTH = 255;

    private TextLimits() {
    }
}
