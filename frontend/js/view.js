import {
    sessionBarEl,
    authViewEl,
    welcomeViewEl,
    deckSelectionViewEl,
    studyViewEl,
    editDeckSelectionViewEl,
    createDeckViewEl,
    editViewEl,
    progressViewEl,
    analyticsViewEl,
    deckListEl,
    deckListStatusEl
} from "./dom.js";

// Counts screen changes. Code that waits on a slow request can note the number when it
// starts and compare it afterwards: if it changed, the user has navigated away (and
// perhaps come back), so the answer belongs to a screen visit that has ended.
let screenVisit = 0;

export function currentScreenVisit() {
    return screenVisit;
}

// Only one main screen should be visible at a time.
export function showView(viewName) {
    screenVisit++;
    // The session bar (username, Home, Log out) shows on every screen except login.
    sessionBarEl.classList.toggle("hidden", viewName === "auth");

    authViewEl.classList.add("hidden");
    welcomeViewEl.classList.add("hidden");
    deckSelectionViewEl.classList.add("hidden");
    studyViewEl.classList.add("hidden");
    editDeckSelectionViewEl.classList.add("hidden");
    createDeckViewEl.classList.add("hidden");
    editViewEl.classList.add("hidden");
    progressViewEl.classList.add("hidden");
    analyticsViewEl.classList.add("hidden");

    if (viewName === "auth") {
        authViewEl.classList.remove("hidden");
    } else if (viewName === "welcome") {
        welcomeViewEl.classList.remove("hidden");
    } else if (viewName === "deckSelection") {
        deckSelectionViewEl.classList.remove("hidden");
    } else if (viewName === "study") {
        studyViewEl.classList.remove("hidden");
    } else if (viewName === "editDeckSelection") {
        editDeckSelectionViewEl.classList.remove("hidden");
    } else if (viewName === "createDeck") {
        createDeckViewEl.classList.remove("hidden");
    } else if (viewName === "edit") {
        editViewEl.classList.remove("hidden");
    } else if (viewName === "progress") {
        progressViewEl.classList.remove("hidden");
    } else if (viewName === "analytics") {
        analyticsViewEl.classList.remove("hidden");
    }
}

export function setDeckListStatus(message, isVisible) {
    deckListStatusEl.textContent = message;
    if (isVisible) {
        deckListStatusEl.classList.remove("hidden");
    } else {
        deckListStatusEl.classList.add("hidden");
    }
}

// Builds one deck-selection button from summary data returned by the list endpoint.
function createDeckButton(deck, onSelect) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "deck-button";

    const name = document.createElement("span");
    name.className = "deck-name";
    name.textContent = deck.name;

    const description = document.createElement("span");
    description.className = "deck-description";
    description.textContent = deck.description || "No description provided.";

    const meta = document.createElement("span");
    meta.className = "deck-meta";
    meta.textContent = `${deck.cardCount} cards`;

    button.append(name, description, meta);
    button.addEventListener("click", () => {
        onSelect(deck.id, deck.name);
    });

    return button;
}

export function renderDeckList(deckSummaries, onSelect) {
    deckListEl.replaceChildren();

    if (deckSummaries.length === 0) {
        setDeckListStatus("No decks available.", true);
        return;
    }

    setDeckListStatus("", false);

    deckSummaries.forEach((deck) => {
        deckListEl.appendChild(createDeckButton(deck, onSelect));
    });
}

export function clearDeckList() {
    deckListEl.replaceChildren();
}
