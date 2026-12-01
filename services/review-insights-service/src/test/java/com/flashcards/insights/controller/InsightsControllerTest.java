package com.flashcards.insights.controller;

import com.flashcards.common.security.AuthenticatedUser;
import com.flashcards.insights.dto.SessionSummary;
import com.flashcards.insights.security.JwtAuthFilter;
import com.flashcards.insights.service.InsightsService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Web Layer Test — loads the Spring MVC slice to check the endpoint's URL, that it
// uses the logged-in user's id, and the JSON field names the page reads.
//
// The token filter is not part of this slice (it has its own tests), so each request
// carries the logged-in user directly, the way the filter attaches it.
@WebMvcTest(InsightsController.class)
class InsightsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InsightsService insightsService;

    @Test
    @DisplayName("GET /api/insights/sessions returns the logged-in user's sessions as JSON")
    void returnsSessionsOfLoggedInUser() throws Exception {
        // Only user 7's sessions exist in the mock, so the response proves the
        // controller asked for the logged-in user's id.
        given(insightsService.recentSessions(7L)).willReturn(List.of(new SessionSummary(
                "session-1", 3L, "SQL Basics", Instant.parse("2026-11-30T15:00:00Z"), Instant.parse("2026-11-30T15:10:00Z"),
                10L, 3L, 0.3)));

        mockMvc.perform(get("/api/insights/sessions")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, new AuthenticatedUser(7L, "SeanPeake")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sessionId").value("session-1"))
                .andExpect(jsonPath("$[0].deckId").value(3))
                .andExpect(jsonPath("$[0].deckName").value("SQL Basics"))
                .andExpect(jsonPath("$[0].startedAt").value("2026-11-30T15:00:00Z"))
                .andExpect(jsonPath("$[0].cardsReviewed").value(10))
                .andExpect(jsonPath("$[0].cardsFlagged").value(3))
                .andExpect(jsonPath("$[0].flagRate").value(0.3));
    }

    @Test
    @DisplayName("A failure while reading returns 500 in the shared {status, message} shape")
    void serverErrorUsesSharedShape() throws Exception {
        given(insightsService.recentSessions(7L)).willThrow(new RuntimeException("database unreachable"));

        mockMvc.perform(get("/api/insights/sessions")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, new AuthenticatedUser(7L, "SeanPeake")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."));
    }

    @Test
    @DisplayName("A client mistake (asking for XML) gets its own 4xx status, not a 500")
    void clientMistakeKeepsItsStatus() throws Exception {
        mockMvc.perform(get("/api/insights/sessions")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, new AuthenticatedUser(7L, "SeanPeake"))
                        .accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    @DisplayName("A wrong method returns 405 in the shared {status, message} shape")
    void wrongMethodUsesSharedShape() throws Exception {
        mockMvc.perform(post("/api/insights/sessions")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, new AuthenticatedUser(7L, "SeanPeake")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.message").value("Method not allowed."));
    }
}
