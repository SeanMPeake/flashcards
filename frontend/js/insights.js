import { fetchRecentSessions } from "./api.js";
import { progressTableEl, progressTableBodyEl, progressStatusEl } from "./dom.js";

// The Progress screen: the user's recent study sessions, newest first.
//
// Everything comes from the Review Insights service alone, deck names included: the
// study events carry each deck's name at the time (event-carried state transfer), so
// this screen never needs the deck service.

function setProgressStatus(message) {
    progressStatusEl.textContent = message;
    progressStatusEl.classList.toggle("hidden", message === "");
}

// When the session started, in the user's own time zone (the server stores UTC).
function formatDate(isoTimestamp) {
    return new Date(isoTimestamp).toLocaleString(undefined, {
        month: "short",
        day: "numeric",
        hour: "numeric",
        minute: "2-digit"
    });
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

// Loads and shows the sessions. Called each time the Progress screen opens, so it
// always shows the latest.
export async function loadProgress() {
    progressTableEl.classList.add("hidden");
    progressTableBodyEl.replaceChildren();
    setProgressStatus("Loading sessions...");

    let sessions;
    try {
        sessions = await fetchRecentSessions();
    } catch (error) {
        setProgressStatus(error.message);
        return;
    }

    if (sessions.length === 0) {
        setProgressStatus("No study sessions yet. Study a deck and your sessions will show here.");
        return;
    }

    for (const session of sessions) {
        progressTableBodyEl.appendChild(createSessionRow(session));
    }
    progressTableEl.classList.remove("hidden");
    setProgressStatus("");
}
