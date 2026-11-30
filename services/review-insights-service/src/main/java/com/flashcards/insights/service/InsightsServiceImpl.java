package com.flashcards.insights.service;

import com.flashcards.insights.dto.SessionSummary;
import com.flashcards.insights.repository.SessionTotals;
import com.flashcards.insights.repository.StudyBatchRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class InsightsServiceImpl implements InsightsService {

    // Enough for the page; keeps one response bounded however long someone studies.
    static final int MAX_SESSIONS = 50;

    private final StudyBatchRepository repository;

    public InsightsServiceImpl(StudyBatchRepository repository) {
        this.repository = repository;
    }

    // Only the logged-in user's own sessions: the user id comes from their token,
    // never from the request, so one user can't ask for another's.
    @Override
    public List<SessionSummary> recentSessions(long userId) {
        return repository.findSessionTotals(userId, PageRequest.of(0, MAX_SESSIONS)).stream()
                .map(InsightsServiceImpl::toSummary)
                .toList();
    }

    private static SessionSummary toSummary(SessionTotals totals) {
        long reviewed = totals.getCardsReviewed();
        long flagged = totals.getCardsFlagged();
        return new SessionSummary(
                totals.getSessionId(),
                totals.getDeckId(),
                totals.getDeckName(),
                totals.getStartedAt(),
                totals.getEndedAt(),
                reviewed,
                flagged,
                flagRate(reviewed, flagged));
    }

    // Flagged as a share of reviewed, rounded to two decimals (0 when nothing was reviewed).
    static double flagRate(long reviewed, long flagged) {
        if (reviewed == 0) {
            return 0.0;
        }
        return Math.round(flagged * 100.0 / reviewed) / 100.0;
    }
}
