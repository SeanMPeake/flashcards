import { fetchRecentSessions } from "./api.js";
import { progressViewEl, progressTableEl, progressTableBodyEl, progressStatusEl } from "./dom.js";

// The Progress screen: the user's recent study sessions, newest first.
//
// Everything comes from the Review Insights service alone, deck names included: the
// study events carry each deck's name at the time (event-carried state transfer), so
// this screen never needs the deck service.

// A batch saved just before opening Progress takes a moment to reach Review Insights
// (the deck service's outbox relay, then RabbitMQ: about 1 to 2 seconds), so the
// screen checks once more after this long and updates the rows in place.
// Exported so the Progress page's Analytics line uses the same delay.
export const FOLLOW_UP_MS = 3000;

// Each load gets a number, and only the latest load's answer is drawn, so a slow,
// older answer never replaces a newer one (the same idea as study.js's guard when the
// user switches decks while one is loading).
let latestLoad = 0;

function setProgressStatus(message) {
    progressStatusEl.textContent = message;
    progressStatusEl.classList.toggle("hidden", message === "");
}

// When the session started, in the user's own time zone (the server stores UTC). The
// year is shown only when it isn't the current one, to keep the usual case short.
function formatDate(isoTimestamp) {
    const date = new Date(isoTimestamp);
    const options = { month: "short", day: "numeric", hour: "numeric", minute: "2-digit" };
    if (date.getFullYear() !== new Date().getFullYear()) {
        options.year = "numeric";
    }
    return date.toLocaleString(undefined, options);
}

// One table row. textContent (never innerHTML), so a deck name can't inject HTML.
// deckName is missing only for sessions stored before the events carried it.
function createSessionRow(session) {
    const row = document.createElement("tr");
    const cells = [
        { text: formatDate(session.startedAt) },
        { text: session.deckName ?? "Unknown deck" },
        { text: String(session.cardsReviewed), number: true },
        { text: String(session.cardsFlagged), number: true },
        { text: `${Math.round(session.flagRate * 100)}%`, number: true }
    ];
    for (const { text, number } of cells) {
        const cell = document.createElement("td");
        cell.textContent = text;
        if (number) {
            cell.className = "number";
        }
        row.appendChild(cell);
    }
    return row;
}

// Rows are replaced all at once when drawn (like the deck lists), never cleared
// first and added later, so two loads can never show a session twice.
function renderSessions(sessions) {
    if (sessions.length === 0) {
        progressTableEl.classList.add("hidden");
        progressTableBodyEl.replaceChildren();
        setProgressStatus("No study sessions yet. Study a deck and your sessions will show here.");
        return;
    }
    progressTableBodyEl.replaceChildren(...sessions.map(createSessionRow));
    progressTableEl.classList.remove("hidden");
    setProgressStatus("");
}

// Loads and draws the sessions.
// - waitFor: something to finish first, e.g. the last study save, so it is included.
// - quiet: refresh in place without the loading message; if it fails, the rows already
//   shown stay.
async function loadProgress({ waitFor = null, quiet = false } = {}) {
    const load = ++latestLoad;
    if (!quiet) {
        progressTableEl.classList.add("hidden");
        setProgressStatus("Loading sessions...");
    }
    if (waitFor) {
        await waitFor;
    }

    let sessions;
    try {
        sessions = await fetchRecentSessions();
    } catch (error) {
        if (load === latestLoad && !quiet) {
            setProgressStatus(error.message);
        }
        return;
    }

    if (load !== latestLoad) {
        return;   // a newer load has started; this answer is out of date
    }
    renderSessions(sessions);
}

// Opens the Progress screen. lastSave is the study save started on the way here
// (it resolves once that save attempt finishes, whether or not it succeeded).
export async function openProgress(lastSave) {
    await loadProgress({ waitFor: lastSave });
    setTimeout(() => {
        if (!progressViewEl.classList.contains("hidden")) {
            loadProgress({ quiet: true });
        }
    }, FOLLOW_UP_MS);
}
