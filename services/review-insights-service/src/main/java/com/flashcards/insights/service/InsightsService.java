package com.flashcards.insights.service;

import com.flashcards.insights.dto.SessionSummary;

import java.util.List;

public interface InsightsService {

    // The user's most recent study sessions, newest first.
    List<SessionSummary> recentSessions(long userId);
}
