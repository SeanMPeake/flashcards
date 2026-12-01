package com.flashcards.analytics.controller;

import com.flashcards.analytics.dto.UsageSummary;
import com.flashcards.analytics.service.UsageSummaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Read endpoint for the Analytics dashboard, reached through the gateway at
// /api/analytics/.
//
// No login is required: the summary is anonymous, system-wide totals with nothing
// about any user, so this service never handles identity at all (no token check, no
// JWT secret). In a real app the dashboard would be restricted to an admin role; this
// app has no roles.
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final UsageSummaryService summaryService;

    public AnalyticsController(UsageSummaryService summaryService) {
        this.summaryService = summaryService;
    }

    // GET /api/analytics/summary: all-time totals plus the last 7 days by hour (UTC).
    @GetMapping("/summary")
    public UsageSummary summary() {
        return summaryService.summary();
    }
}
