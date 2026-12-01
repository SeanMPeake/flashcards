package com.flashcards.analytics.service;

import com.flashcards.analytics.dto.UsageSummary;
import com.flashcards.analytics.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Builds the anonymous usage summary: all-time totals plus the last 7 days of hourly
// totals. Nothing in it refers to any user.
@Service
public class UsageSummaryService {

    // 7 days of hours, counting the current (still filling) hour as the newest.
    static final Duration WINDOW = Duration.ofDays(7);

    private final AnalyticsRepository repository;

    public UsageSummaryService(AnalyticsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public UsageSummary summary() {
        return summary(Instant.now());
    }

    // `now` is passed in so tests can fix the time.
    UsageSummary summary(Instant now) {
        AnalyticsRepository.AllTimeSums sums = repository.allTimeSums();
        UsageSummary.Totals allTime = new UsageSummary.Totals(
                sums.getCardsReviewed(), sums.getCardsFlagged(), sums.getBatches(),
                flagRate(sums.getCardsReviewed(), sums.getCardsFlagged()));

        Instant since = now.truncatedTo(ChronoUnit.HOURS).minus(WINDOW).plus(Duration.ofHours(1));
        var hours = repository.findByHourStartGreaterThanEqualOrderByHourStart(since).stream()
                .map(h -> new UsageSummary.HourTotals(h.getHourStart(), h.getCardsReviewed(),
                        h.getCardsFlagged(), h.getBatches()))
                .toList();

        return new UsageSummary(allTime, hours);
    }

    // Flagged as a share of reviewed, rounded to two decimals (0 when nothing was
    // reviewed), the same rounding Review Insights uses for its sessions.
    static double flagRate(long reviewed, long flagged) {
        if (reviewed == 0) {
            return 0.0;
        }
        return Math.round(flagged * 100.0 / reviewed) / 100.0;
    }
}
