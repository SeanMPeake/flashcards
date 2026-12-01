import { fetchAnalyticsSummary } from "./api.js";
import { FOLLOW_UP_MS } from "./insights.js";
import {
    analyticsBusiestEl,
    analyticsContentEl,
    analyticsDaysChartEl,
    analyticsFlagRateEl,
    analyticsHoursChartEl,
    analyticsStatusEl,
    analyticsStudySavesEl,
    analyticsTotalReviewedEl,
    analyticsWeekTotalEl,
    progressAnalyticsLineEl,
    progressAnalyticsTextEl,
    progressViewEl
} from "./dom.js";

// The Analytics dashboard, and the one-line summary at the bottom of the Progress
// page. Both read the Analytics service's anonymous, system-wide totals; nothing here
// is about the logged-in user.
//
// The server sends hourly totals in UTC. They are grouped here into days and hours of
// the day in the viewer's own time zone, so "busiest hour" means the viewer's local
// hour. The 7 days are today plus the 6 days before it, in local time. The server sends
// 168 hours, which covers those 7 local days except in a week when the clocks went back
// (daylight saving time ends): that local week is 169 hours, so its earliest hour shows
// no activity. Accepted as a one-hour-a-year gap.

// Each dashboard load gets a number and only the latest is drawn, like the Progress
// page, so a slow, older answer never replaces a newer one.
let latestLoad = 0;
let latestLineLoad = 0;

function setAnalyticsStatus(message) {
    analyticsStatusEl.textContent = message;
    analyticsStatusEl.classList.toggle("hidden", message === "");
}

function formatCount(n) {
    return n.toLocaleString();
}

function formatRate(rate) {
    return `${Math.round(rate * 100)}%`;
}

// Today and the 6 days before it, at local midnight, oldest first.
function lastSevenLocalDays(now) {
    const days = [];
    for (let back = 6; back >= 0; back--) {
        const day = new Date(now);
        day.setHours(0, 0, 0, 0);
        day.setDate(day.getDate() - back);
        days.push(day);
    }
    return days;
}

function localDayKey(date) {
    return `${date.getFullYear()}-${date.getMonth()}-${date.getDate()}`;
}

// Groups the UTC hourly totals into the viewer's local days and hours of the day, and
// adds up the 7-day totals.
export function groupHours(hours, now = new Date()) {
    const days = lastSevenLocalDays(now).map((date) => ({ date, cardsReviewed: 0 }));
    const daysByKey = new Map(days.map((day) => [localDayKey(day.date), day]));
    const hoursOfDay = Array.from({ length: 24 }, (_, hour) => ({ hour, cardsReviewed: 0 }));
    let cardsReviewed = 0;
    let cardsFlagged = 0;

    for (const total of hours) {
        const local = new Date(total.hourStart);
        const day = daysByKey.get(localDayKey(local));
        if (!day) {
            continue;   // just outside the local 7 days (time-zone edge)
        }
        day.cardsReviewed += total.cardsReviewed;
        hoursOfDay[local.getHours()].cardsReviewed += total.cardsReviewed;
        cardsReviewed += total.cardsReviewed;
        cardsFlagged += total.cardsFlagged;
    }
    return { days, hoursOfDay, cardsReviewed, cardsFlagged };
}

// "3 PM" style label for an hour of the day, in the viewer's locale.
function hourLabel(hour) {
    return new Date(2000, 0, 1, hour).toLocaleTimeString(undefined, { hour: "numeric" });
}

// Plain HTML bars, tallest = the largest value; the exact value shows on hover.
// textContent only, never innerHTML.
function renderBars(chartEl, items, labelOf, valueOf) {
    const max = Math.max(1, ...items.map(valueOf));
    chartEl.replaceChildren(...items.map((item) => {
        const column = document.createElement("div");
        column.className = "bar-column";

        const bar = document.createElement("div");
        bar.className = "bar";
        bar.style.height = `${(valueOf(item) / max) * 100}%`;
        bar.title = `${formatCount(valueOf(item))} cards reviewed`;

        const label = document.createElement("span");
        label.className = "bar-label";
        label.textContent = labelOf(item);

        column.append(bar, label);
        return column;
    }));
}

function renderDashboard(summary) {
    analyticsTotalReviewedEl.textContent = formatCount(summary.allTime.cardsReviewed);
    analyticsFlagRateEl.textContent = formatRate(summary.allTime.flagRate);
    analyticsStudySavesEl.textContent = formatCount(summary.allTime.studySaves);

    const week = groupHours(summary.lastSevenDaysByHour);
    analyticsWeekTotalEl.textContent = `${formatCount(week.cardsReviewed)} cards reviewed this week.`;
    renderBars(analyticsDaysChartEl, week.days,
        (day) => day.date.toLocaleDateString(undefined, { weekday: "short" }),
        (day) => day.cardsReviewed);

    const busiest = week.hoursOfDay.reduce((a, b) => (b.cardsReviewed > a.cardsReviewed ? b : a));
    analyticsBusiestEl.textContent = busiest.cardsReviewed > 0
        ? `Busiest hour: ${hourLabel(busiest.hour)}.`
        : "No activity in the last 7 days.";
    // Label every third hour so the labels don't crowd; every bar still shows its value on hover.
    renderBars(analyticsHoursChartEl, week.hoursOfDay,
        (h) => (h.hour % 3 === 0 ? hourLabel(h.hour) : ""),
        (h) => h.cardsReviewed);
}

// Loads and draws the dashboard. Called each time the Analytics screen opens.
export async function loadAnalytics() {
    const load = ++latestLoad;
    analyticsContentEl.classList.add("hidden");
    setAnalyticsStatus("Loading analytics...");

    let summary;
    try {
        summary = await fetchAnalyticsSummary();
    } catch (error) {
        if (load === latestLoad) {
            setAnalyticsStatus(error.message);
        }
        return;
    }
    if (load !== latestLoad) {
        return;   // a newer load has started; this answer is out of date
    }

    if (summary.allTime.studySaves === 0) {
        setAnalyticsStatus("No activity recorded yet.");
        return;
    }
    renderDashboard(summary);
    analyticsContentEl.classList.remove("hidden");
    setAnalyticsStatus("");
}

// The Progress page's one-line summary of everyone's activity. It loads on its own:
// if Analytics can't be reached, the line just stays hidden and the user's own
// sessions (from Review Insights) are unaffected.
//
// Like the session table above it (see openProgress in insights.js), it waits for the
// study save made on the way to the page, then checks once more after FOLLOW_UP_MS, so
// a session studied just before opening Progress is counted in both and the two never
// disagree. The quiet re-check updates the line in place and keeps it if it fails.
export async function loadAnalyticsLine(lastSave = null) {
    await refreshAnalyticsLine({ waitFor: lastSave });
    setTimeout(() => {
        if (!progressViewEl.classList.contains("hidden")) {
            refreshAnalyticsLine({ quiet: true });
        }
    }, FOLLOW_UP_MS);
}

async function refreshAnalyticsLine({ waitFor = null, quiet = false } = {}) {
    const load = ++latestLineLoad;
    if (!quiet) {
        progressAnalyticsLineEl.classList.add("hidden");
    }
    if (waitFor) {
        await waitFor;
    }

    let summary;
    try {
        summary = await fetchAnalyticsSummary();
    } catch {
        return;   // quiet: the line already shown stays; otherwise it stays hidden
    }
    if (load !== latestLineLoad) {
        return;
    }

    const week = groupHours(summary.lastSevenDaysByHour);
    const rate = week.cardsReviewed === 0 ? 0 : week.cardsFlagged / week.cardsReviewed;
    progressAnalyticsTextEl.textContent = week.cardsReviewed === 0
        ? "Across everyone, last 7 days (Analytics): no activity yet."
        : `Across everyone, last 7 days (Analytics): ${formatCount(week.cardsReviewed)} cards reviewed, ${formatRate(rate)} flagged.`;
    progressAnalyticsLineEl.classList.remove("hidden");
}
