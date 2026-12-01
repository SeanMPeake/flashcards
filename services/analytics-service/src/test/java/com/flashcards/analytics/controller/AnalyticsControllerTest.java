package com.flashcards.analytics.controller;

import com.flashcards.analytics.dto.UsageSummary;
import com.flashcards.analytics.service.UsageSummaryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Web Layer Test — the summary endpoint's URL, that it needs no login, the JSON field
// names the dashboard reads, and the shared error shape.
@WebMvcTest(AnalyticsController.class)
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UsageSummaryService summaryService;

    @Test
    @DisplayName("GET /api/analytics/summary returns the totals and hours as JSON, with no login")
    void returnsSummary() throws Exception {
        given(summaryService.summary()).willReturn(new UsageSummary(
                new UsageSummary.Totals(300, 54, 60, 0.18),
                List.of(new UsageSummary.HourTotals(Instant.parse("2026-12-01T15:00:00Z"), 5, 1, 1))));

        mockMvc.perform(get("/api/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allTime.cardsReviewed").value(300))
                .andExpect(jsonPath("$.allTime.cardsFlagged").value(54))
                .andExpect(jsonPath("$.allTime.studySaves").value(60))
                .andExpect(jsonPath("$.allTime.flagRate").value(0.18))
                .andExpect(jsonPath("$.lastSevenDaysByHour[0].hourStart").value("2026-12-01T15:00:00Z"))
                .andExpect(jsonPath("$.lastSevenDaysByHour[0].cardsReviewed").value(5));
    }

    @Test
    @DisplayName("A client mistake (asking for XML) gets its own 4xx status, not a 500")
    void clientMistakeKeepsItsStatus() throws Exception {
        // A real summary to send, so the request for a format we can't produce fails.
        given(summaryService.summary()).willReturn(new UsageSummary(
                new UsageSummary.Totals(0, 0, 0, 0.0), List.of()));

        mockMvc.perform(get("/api/analytics/summary").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    @DisplayName("A failure returns 500 in the shared {status, message} shape")
    void serverErrorUsesSharedShape() throws Exception {
        given(summaryService.summary()).willThrow(new RuntimeException("database unreachable"));

        mockMvc.perform(get("/api/analytics/summary"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."));
    }
}
