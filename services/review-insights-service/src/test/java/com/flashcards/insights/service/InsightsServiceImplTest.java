package com.flashcards.insights.service;

import com.flashcards.insights.dto.SessionSummary;
import com.flashcards.insights.repository.SessionTotals;
import com.flashcards.insights.repository.StudyBatchRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

// Service Unit Test — InsightsServiceImpl turns the database's per-session totals
// into the summaries the page shows. (The totals query itself runs in Postgres and
// was checked live.)
@ExtendWith(MockitoExtension.class)
class InsightsServiceImplTest {

    @Mock
    private StudyBatchRepository repository;

    @InjectMocks
    private InsightsServiceImpl insightsService;

    private record Totals(String getSessionId, Long getDeckId, String getDeckName, Instant getStartedAt,
                          Instant getEndedAt, Long getCardsReviewed, Long getCardsFlagged) implements SessionTotals {
    }

    @Test
    @DisplayName("Asks only for this user's sessions, capped at 50")
    void asksForThisUsersSessions() {
        given(repository.findSessionTotals(eq(1L), any())).willReturn(List.of());

        insightsService.recentSessions(1L);

        then(repository).should().findSessionTotals(1L, PageRequest.of(0, InsightsServiceImpl.MAX_SESSIONS));
    }

    @Test
    @DisplayName("Returns each session's totals with its flag rate")
    void returnsTotalsWithFlagRate() {
        Instant start = Instant.parse("2026-11-30T15:00:00Z");
        Instant end = Instant.parse("2026-11-30T15:10:00Z");
        given(repository.findSessionTotals(eq(1L), any()))
                .willReturn(List.of(new Totals("session-1", 3L, "SQL Basics", start, end, 10L, 3L)));

        List<SessionSummary> sessions = insightsService.recentSessions(1L);

        assertEquals(List.of(new SessionSummary("session-1", 3L, "SQL Basics", start, end, 10L, 3L, 0.3)), sessions);
    }

    @Test
    @DisplayName("Flag rate is flagged / reviewed, rounded to two decimals, and 0 when nothing was reviewed")
    void flagRate() {
        assertEquals(0.33, InsightsServiceImpl.flagRate(3, 1));
        assertEquals(1.0, InsightsServiceImpl.flagRate(5, 5));
        assertEquals(0.0, InsightsServiceImpl.flagRate(0, 0));
    }
}
