package com.flashcards.analytics.service;

import com.flashcards.analytics.dto.UsageSummary;
import com.flashcards.analytics.model.HourlyTotal;
import com.flashcards.analytics.repository.AnalyticsRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

// Unit Test — UsageSummaryService: all-time totals with the flag rate, and the last
// 7 days of hours (the window ends with the current hour).
@ExtendWith(MockitoExtension.class)
class UsageSummaryServiceTest {

    @Mock
    private AnalyticsRepository repository;

    @InjectMocks
    private UsageSummaryService service;

    private record Sums(long getCardsReviewed, long getCardsFlagged, long getBatches)
            implements AnalyticsRepository.AllTimeSums {
    }

    private static HourlyTotal hour(String start, long reviewed, long flagged, long batches) throws Exception {
        HourlyTotal h = new HourlyTotal();
        set(h, "hourStart", Instant.parse(start));
        set(h, "cardsReviewed", reviewed);
        set(h, "cardsFlagged", flagged);
        set(h, "batches", batches);
        return h;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    @DisplayName("All-time totals carry the flag rate, rounded to two decimals")
    void allTimeTotals() {
        given(repository.allTimeSums()).willReturn(new Sums(300, 54, 60));
        given(repository.findByHourStartGreaterThanEqualOrderByHourStart(any())).willReturn(List.of());

        UsageSummary.Totals allTime = service.summary(Instant.parse("2026-12-01T15:30:00Z")).allTime();

        assertEquals(new UsageSummary.Totals(300, 54, 60, 0.18), allTime);
    }

    @Test
    @DisplayName("With no activity yet, every total is 0, and so is the flag rate")
    void noActivity() {
        given(repository.allTimeSums()).willReturn(new Sums(0, 0, 0));
        given(repository.findByHourStartGreaterThanEqualOrderByHourStart(any())).willReturn(List.of());

        UsageSummary summary = service.summary(Instant.parse("2026-12-01T15:30:00Z"));

        assertEquals(new UsageSummary.Totals(0, 0, 0, 0.0), summary.allTime());
        assertTrue(summary.lastSevenDaysByHour().isEmpty());
    }

    @Test
    @DisplayName("The last 7 days are 168 hours ending with the current hour, returned oldest first")
    void lastSevenDaysWindow() throws Exception {
        given(repository.allTimeSums()).willReturn(new Sums(9, 2, 2));
        given(repository.findByHourStartGreaterThanEqualOrderByHourStart(Instant.parse("2026-11-24T16:00:00Z")))
                .willReturn(List.of(hour("2026-11-30T19:00:00Z", 4, 1, 1), hour("2026-12-01T15:00:00Z", 5, 1, 1)));

        UsageSummary summary = service.summary(Instant.parse("2026-12-01T15:30:00Z"));

        // 2026-12-01 15:00 is the current hour; 167 hours before it is 2026-11-24 16:00.
        then(repository).should().findByHourStartGreaterThanEqualOrderByHourStart(Instant.parse("2026-11-24T16:00:00Z"));
        assertEquals(List.of(
                new UsageSummary.HourTotals(Instant.parse("2026-11-30T19:00:00Z"), 4, 1, 1),
                new UsageSummary.HourTotals(Instant.parse("2026-12-01T15:00:00Z"), 5, 1, 1)),
                summary.lastSevenDaysByHour());
    }
}
