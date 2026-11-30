package com.flashcards.controller;

import com.flashcards.common.security.AuthenticatedUser;
import com.flashcards.dto.response.GeneratedCardResponse;
import com.flashcards.dto.response.GeneratedDeckResponse;
import com.flashcards.exception.DeckGenerationUnavailableException;
import com.flashcards.generation.DeckGenerationService;
import com.flashcards.security.JwtAuthFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Web Layer Test — the generator endpoints' URLs, JSON field names and error responses.
// The service is mocked; its rules are tested in DeckGenerationServiceTest.
@WebMvcTest(DeckGenerationController.class)
class DeckGenerationControllerTest {

    private static final AuthenticatedUser USER = new AuthenticatedUser(1L, "SeanPeake");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeckGenerationService generationService;

    @Test
    @DisplayName("GET /api/decks/generate/topics returns the topic list")
    void returnsTopics() throws Exception {
        given(generationService.topics()).willReturn(List.of("SQL Basics", "US History"));

        mockMvc.perform(get("/api/decks/generate/topics").requestAttr(JwtAuthFilter.AUTHENTICATED_USER, USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("SQL Basics"))
                .andExpect(jsonPath("$[1]").value("US History"));
    }

    @Test
    @DisplayName("POST /api/decks/generate returns a draft deck with frontText/backText cards")
    void returnsDraftDeck() throws Exception {
        given(generationService.generate("SQL Basics")).willReturn(new GeneratedDeckResponse(
                "SQL Basics", "A starter deck.", List.of(new GeneratedCardResponse("What is a JOIN?", "Combines rows."))));

        mockMvc.perform(post("/api/decks/generate")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"SQL Basics\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("SQL Basics"))
                .andExpect(jsonPath("$.cards[0].frontText").value("What is a JOIN?"))
                .andExpect(jsonPath("$.cards[0].backText").value("Combines rows."));
    }

    @Test
    @DisplayName("A missing topic returns 400 without generating")
    void rejectsMissingTopic() throws Exception {
        mockMvc.perform(post("/api/decks/generate")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        then(generationService).should(never()).generate(any());
    }

    @Test
    @DisplayName("A topic not on the list returns 400 with the service's message")
    void rejectsUnknownTopic() throws Exception {
        given(generationService.generate("Anything")).willThrow(
                new IllegalArgumentException("topic must be one of the listed topics"));

        mockMvc.perform(post("/api/decks/generate")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Anything\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("topic must be one of the listed topics"));
    }

    @Test
    @DisplayName("A failed generation returns 503 'Unable to generate a deck right now.' in the shared shape")
    void returnsServiceUnavailableWhenGenerationFails() throws Exception {
        given(generationService.generate("SQL Basics")).willThrow(
                new DeckGenerationUnavailableException("every attempt failed"));

        mockMvc.perform(post("/api/decks/generate")
                        .requestAttr(JwtAuthFilter.AUTHENTICATED_USER, USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"SQL Basics\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value("Unable to generate a deck right now."));
    }
}
