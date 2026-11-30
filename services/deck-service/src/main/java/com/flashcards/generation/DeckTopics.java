package com.flashcards.generation;

import java.util.List;

// The fixed list of subjects a starter deck can be generated for. The user picks one;
// nothing they type is ever sent to the AI provider (only the chosen topic, which also
// keeps the prompts predictable). The page asks the server for this list, so the
// list the page shows and the list the server accepts can never drift apart.
public final class DeckTopics {

    public static final List<String> TOPICS = List.of(
            "Java Basics",
            "SQL Basics",
            "Data Structures",
            "Algorithms",
            "Networking Basics",
            "Cybersecurity Basics",
            "US History",
            "World Geography",
            "Biology Basics",
            "Chemistry Basics",
            "Spanish Vocabulary",
            "Personal Finance");

    private DeckTopics() {
    }
}
