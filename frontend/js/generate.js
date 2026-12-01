import { fetchGenerationTopics, generateDeck } from "./api.js";
import {
    deckSelectionViewEl,
    generateDeckButtonEl,
    generateDeckRowEl,
    generateTopicSelectEl
} from "./dom.js";
import { setDeckListStatus } from "./view.js";

// "Generate a starter deck" on Study Mode's deck list: the user picks a topic, the
// deck service generates 15 cards with AI and saves them as the user's deck, and the
// user goes straight into studying it. The deck stays editable in Build/Edit Decks.

// The topics never change while the app runs, so they're loaded once.
let topics = null;

// Fills the topic dropdown and shows the row. If the topics can't be loaded, the row
// stays hidden and the deck list works as usual.
export async function loadGenerationTopics() {
    if (!topics) {
        try {
            topics = await fetchGenerationTopics();
        } catch {
            generateDeckRowEl.classList.add("hidden");
            return;   // try again next time the screen opens
        }
        generateTopicSelectEl.replaceChildren(...topics.map((topic) => {
            const option = document.createElement("option");
            option.value = topic;
            option.textContent = topic;
            return option;
        }));
    }
    generateDeckRowEl.classList.remove("hidden");
}

// Generates a deck for the selected topic, then hands it to onGenerated(id, name)
// to open it. The button is disabled meanwhile, so one click makes one deck.
export async function handleGenerateDeck(onGenerated) {
    const topic = generateTopicSelectEl.value;
    if (!topic) {
        return;
    }

    generateDeckButtonEl.disabled = true;
    generateDeckButtonEl.textContent = "Generating...";
    setDeckListStatus("", false);

    try {
        const deck = await generateDeck(topic);
        // Open it only if the user is still on this screen; if they've moved on, the
        // deck is still saved and appears in their deck list.
        if (!deckSelectionViewEl.classList.contains("hidden")) {
            await onGenerated(deck.id, deck.name);
        }
    } catch (error) {
        setDeckListStatus(error.message, true);
    } finally {
        generateDeckButtonEl.disabled = false;
        generateDeckButtonEl.textContent = "Generate";
    }
}
