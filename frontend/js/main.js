import { fetchDeckSummaries, setUnauthorizedHandler } from "./api.js";
import { clearSession, getUsername, isLoggedIn } from "./auth.js";
import { initLoginView, resetLoginView } from "./login.js";
import { stopSaving } from "./studySaver.js";
import {
    sessionUsernameEl,
    homeButtonEl,
    progressButtonEl,
    progressBackButtonEl,
    progressAnalyticsLinkEl,
    analyticsButtonEl,
    analyticsBackButtonEl,
    logoutButtonEl,
    studyModeButtonEl,
    editModeButtonEl,
    generateDeckButtonEl,
    backToHomeButtonEl,
    backToDecksButtonEl,
    flashcardEl,
    prevButtonEl,
    nextButtonEl,
    editBackToHomeButtonEl,
    addDeckButtonEl,
    createDeckBackButtonEl,
    createDeckSubmitButtonEl,
    backToEditDecksButtonEl,
    saveDeckButtonEl,
    deleteDeckButtonEl,
    addCardButtonEl,
    saveCardButtonEl,
    deleteCardButtonEl
} from "./dom.js";
import { clearDeckList, renderDeckList, setDeckListStatus, showView } from "./view.js";
import {
    clearSelectedDeck,
    leaveStudy,
    flipCard,
    renderStudyView,
    setSelectedDeck,
    showNextCard,
    showPreviousCard
} from "./study.js";
import {
    handleCreateDeck,
    handleDeleteCard,
    handleDeleteDeck,
    handleNewCard,
    handleSaveCard,
    handleSaveDeck,
    initCreateDeckForm,
    loadDeckForEdit,
    loadEditDeckSummaries,
    onDeckSelected
} from "./edit.js";
import { openProgress } from "./insights.js";
import { loadAnalytics, loadAnalyticsLine } from "./analytics.js";
import { handleGenerateDeck, loadGenerationTopics } from "./generate.js";

// — Login session —

// Shows the home screen with the logged-in user's name in the session bar.
function showHome() {
    sessionUsernameEl.textContent = getUsername();
    showView("welcome");
}

// Shows the login screen, optionally with a message (e.g. after a session ends).
function showLogin(message) {
    clearSelectedDeck();
    renderStudyView();
    resetLoginView(message);
    showView("auth");
}

initLoginView(showHome);

// Leaving study starts saving outstanding progress in the background; navigation
// doesn't wait for it.
homeButtonEl.addEventListener("click", () => {
    leaveStudy();
    showHome();
});

// Progress, like Home, can be pressed mid-study, so it saves outstanding progress
// too. Like Log out, it waits for that save (the screen switches straight away and
// shows "Loading sessions..."), so the session just studied is included.
// The session table and the Analytics line both wait for the same save, so they
// count the same sessions.
function openProgressPage(lastSave) {
    showView("progress");
    openProgress(lastSave);
    loadAnalyticsLine(lastSave);
}

progressButtonEl.addEventListener("click", () => {
    openProgressPage(leaveStudy());
});

progressBackButtonEl.addEventListener("click", () => {
    showView("welcome");
});

// Analytics, like Home and Progress, can be pressed mid-study, so it starts saving
// outstanding progress first. It doesn't wait for that save: the dashboard shows
// everyone's activity, where one batch arriving a moment later makes no difference.
// Where Analytics' Back button returns to: Progress if the user came from its
// "See analytics" link, otherwise Home.
let analyticsReturnsTo = "welcome";

analyticsButtonEl.addEventListener("click", () => {
    leaveStudy();
    analyticsReturnsTo = "welcome";
    showView("analytics");
    loadAnalytics();
});

progressAnalyticsLinkEl.addEventListener("click", () => {
    analyticsReturnsTo = "progress";
    showView("analytics");
    loadAnalytics();
});

analyticsBackButtonEl.addEventListener("click", () => {
    if (analyticsReturnsTo === "progress") {
        openProgressPage(null);   // reloaded, so it's current; nothing to save first
    } else {
        showView("welcome");
    }
});

// Log out waits for one save attempt (at most a few seconds) while the login token
// is still valid; after logout there is no token left to retry with.
logoutButtonEl.addEventListener("click", async () => {
    await leaveStudy();
    stopSaving();
    clearSession();
    showLogin();
});

// Any deck or study request that comes back 401 means the token is missing or
// expired: stop background saving (it can't succeed without a token) and return
// to the login screen.
setUnauthorizedHandler(() => {
    stopSaving();
    showLogin("Your session has ended. Please log in again.");
});

// The deck selection screen only needs summary data, not full card payloads.
async function loadDeckSummaries() {
    clearDeckList();
    setDeckListStatus("Loading decks...", true);

    try {
        const deckSummaries = await fetchDeckSummaries();
        renderDeckList(deckSummaries, selectDeck);
    } catch (error) {
        setDeckListStatus(error.message, true);
    }
}

// Starts a study session for the selected deck.
// The deck summary already has the name; the backend handles loading card data.
async function selectDeck(deckId, deckName) {
    showView("study");
    await setSelectedDeck(deckId, deckName);
}

// Wire up navigation and study interactions after the module loads.
studyModeButtonEl.addEventListener("click", async () => {
    showView("deckSelection");
    loadGenerationTopics();
    await loadDeckSummaries();
});

// A generated deck is already saved. generate.js decides when to refresh the deck
// list and whether to open the deck (see handleGenerateDeck); opening it uses the same
// path as picking any deck.
generateDeckButtonEl.addEventListener("click", async () => {
    await handleGenerateDeck({
        onOpen: selectDeck,
        onRefreshList: loadDeckSummaries
    });
});

editModeButtonEl.addEventListener("click", async () => {
    showView("editDeckSelection");
    await loadEditDeckSummaries();
});

// — Edit deck selection —

editBackToHomeButtonEl.addEventListener("click", () => {
    showView("welcome");
});

addDeckButtonEl.addEventListener("click", () => {
    showView("createDeck");
    initCreateDeckForm();
});

createDeckBackButtonEl.addEventListener("click", () => {
    showView("editDeckSelection");
});

createDeckSubmitButtonEl.addEventListener("click", async () => {
    await handleCreateDeck();
});

// Register the view transition that fires when a deck is selected from the edit list.
onDeckSelected(() => showView("edit"));

// Wire deck selection — edit.js renders the list, main.js delegates clicks via event delegation.
document.getElementById("edit-deck-list").addEventListener("click", async (e) => {
    const button = e.target.closest("[data-deck-id]");
    if (button) await loadDeckForEdit(Number(button.dataset.deckId));
});

// — Edit view —

backToEditDecksButtonEl.addEventListener("click", async () => {
    showView("editDeckSelection");
    await loadEditDeckSummaries();
});

saveDeckButtonEl.addEventListener("click", async () => {
    await handleSaveDeck();
});

deleteDeckButtonEl.addEventListener("click", async () => {
    await handleDeleteDeck(async () => {
        showView("editDeckSelection");
        await loadEditDeckSummaries();
    });
});

addCardButtonEl.addEventListener("click", () => {
    handleNewCard();
});

saveCardButtonEl.addEventListener("click", async () => {
    await handleSaveCard();
});

deleteCardButtonEl.addEventListener("click", async () => {
    await handleDeleteCard();
});

backToHomeButtonEl.addEventListener("click", () => {
    showView("welcome");
});

backToDecksButtonEl.addEventListener("click", () => {
    leaveStudy();
    showView("deckSelection");
});

flashcardEl.addEventListener("click", flipCard);
prevButtonEl.addEventListener("click", showPreviousCard);
nextButtonEl.addEventListener("click", showNextCard);

// On page load: a valid saved login goes straight home; otherwise log in.
renderStudyView();
if (isLoggedIn()) {
    showHome();
} else {
    showLogin();
}
