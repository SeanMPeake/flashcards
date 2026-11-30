package com.flashcards.insights.controller;

import com.flashcards.common.security.AuthenticatedUser;
import com.flashcards.insights.dto.SessionSummary;
import com.flashcards.insights.security.JwtAuthFilter;
import com.flashcards.insights.service.InsightsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Read endpoint for the Review Insights page. Reached through the gateway at
// /api/insights/; @RequestAttribute reads the logged-in user that JwtAuthFilter
// attached to the request.
@RestController
@RequestMapping("/api/insights")
public class InsightsController {

    private final InsightsService insightsService;

    public InsightsController(InsightsService insightsService) {
        this.insightsService = insightsService;
    }

    // GET /api/insights/sessions: the logged-in user's recent sessions, newest first.
    @GetMapping("/sessions")
    public List<SessionSummary> recentSessions(
            @RequestAttribute(JwtAuthFilter.AUTHENTICATED_USER) AuthenticatedUser user) {
        return insightsService.recentSessions(user.userId());
    }
}
