package com.flashcards.analytics.dto;

import java.time.Instant;
import java.util.List;

// Body of GET /api/analytics/summary: anonymous, system-wide study activity, e.g.
// {"allTime":{"cardsReviewed":1240,"cardsFlagged":223,"studySaves":250,"flagRate":0.18},
//  "lastSevenDaysByHour":[{"hourStart":"2026-12-01T15:00:00Z","cardsReviewed":5,
//                          "cardsFlagged":1,"studySaves":1}, ...]}
//
// The hours are UTC and include only hours with activity. The page groups them into
// days and hours of the day in the viewer's own time zone, so "peak hour" means the
// viewer's local hour, and adds them up for the 7-day totals.
public record UsageSummary(Totals allTime, List<HourTotals> lastSevenDaysByHour) {

    // flagRate is cardsFlagged / cardsReviewed (0 to 1, two decimals; 0 with no activity).
    public record Totals(long cardsReviewed, long cardsFlagged, long studySaves, double flagRate) {
    }

    public record HourTotals(Instant hourStart, long cardsReviewed, long cardsFlagged, long studySaves) {
    }
}
