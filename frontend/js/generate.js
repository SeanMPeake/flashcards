import { fetchGenerationTopics, generateDeck } from "./api.js";
import { getToken } from "./auth.js";
import {
    generateDeckButtonEl,
    generateDeckRowEl,
    generateDeckStatusEl,
    generateTopicSelectEl
} from "./dom.js";
import { currentScreenVisit } from "./view.js";

// "Generate a starter deck" on Study Mode's deck list: the user picks a topic, the
// deck service generates 15 cards with AI and saves them as the user's deck, and the
// user goes straight into studying it. The deck stays editable in Build/Edit Decks.

// The topics never change while the app runs, so they're loaded once.
let topics = null;

// This row has its own status line, so its messages and the deck list's ("Loading
// decks...", "No decks available.") never overwrite each other.
function setGenerateStatus(message) {
    generateDeckStatusEl.textContent = message;
    generateDeckStatusEl.classList.toggle("hidden", message === "");
}

// Fills the topic dropdown and shows the row. If the topics can't be loaded (or there
// are none), the row stays hidden and the deck list works as usual.
export async function loadGenerationTopics() {
    setGenerateStatus("");
    if (!topics) {
        let loaded;
        try {
            loaded = await fetchGenerationTopics();
        } catch {
            generateDeckRowEl.classList.add("hidden");
            return;   // try again next time the screen opens
        }
        if (loaded.length === 0) {
            generateDeckRowEl.classList.add("hidden");
            return;
        }
        topics = loaded;
        generateTopicSelectEl.replaceChildren(...topics.map((topic) => {
            const option = document.createElement("option");
            option.value = topic;
            option.textContent = topic;
            return option;
        }));
    }
    generateDeckRowEl.classList.remove("hidden");
}

// Generates a deck for the selected topic. The button is disabled meanwhile, so one
// click makes one deck.
//
// Generation takes a few seconds, and the user may do something else meanwhile, so
// the answer is only acted on if it still belongs to the same situation:
// - Same login: the deck was saved for whoever was logged in at the click. If they
//   have logged out, or someone else has logged in, the answer is ignored entirely
//   (the server would refuse to show that deck to anyone else anyway).
// - Same screen visit: only if the user hasn't navigated away since the click is the
//   deck opened (onOpen); otherwise they aren't pulled into it unexpectedly.
// For the same login, the deck list is refreshed (onRefreshList) after success or
// failure, so a new deck always appears there; after a failure this also shows a deck
// that was saved even though its response was lost.
export async function handleGenerateDeck({ onOpen, onRefreshList }) {
    const topic = generateTopicSelectEl.value;
    if (!topic) {
        return;
    }

    const startedWith = { token: getToken(), visit: currentScreenVisit() };
    const sameLogin = () => getToken() === startedWith.token;
    const sameVisit = () => currentScreenVisit() === startedWith.visit;

    generateDeckButtonEl.disabled = true;
    generateDeckButtonEl.textContent = "Generating...";
    setGenerateStatus("");

    try {
        const deck = await generateDeck(topic);
        if (!sameLogin()) {
            return;
        }
        onRefreshList();
        if (sameVisit()) {
            await onOpen(deck.id, deck.name);
        }
    } catch (error) {
        if (!sameLogin()) {
            return;
        }
        onRefreshList();
        if (sameVisit()) {
            setGenerateStatus(error.message);
        }
    } finally {
        generateDeckButtonEl.disabled = false;
        generateDeckButtonEl.textContent = "Generate";
    }
}
