package com.flashcards.analytics.repository;

import com.flashcards.analytics.model.HourlyTotal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// The two writes AnalyticsRecorder makes for each event (in one transaction), and the
// reads behind the usage summary.
//
// Known gap (as in Review Insights): unit tests mock this repository, so the SQL is
// checked live; at scale, an integration test against a real Postgres.
public interface AnalyticsRepository extends JpaRepository<HourlyTotal, Instant> {

    // Sums of every hour ever recorded (zeros when there is no activity yet).
    interface AllTimeSums {
        long getCardsReviewed();

        long getCardsFlagged();

        long getBatches();
    }

    @Query("""
        SELECT COALESCE(SUM(h.cardsReviewed), 0) AS cardsReviewed,
               COALESCE(SUM(h.cardsFlagged), 0) AS cardsFlagged,
               COALESCE(SUM(h.batches), 0) AS batches
        FROM HourlyTotal h
        """)
    AllTimeSums allTimeSums();

    // The hours with activity from `since` onwards, oldest first.
    List<HourlyTotal> findByHourStartGreaterThanEqualOrderByHourStart(Instant since);

    // Records an event's hash as processed, unless it already is. Returns 1 if it was
    // new, 0 if it was a duplicate. The primary key decides in one atomic step, so two
    // copies of an event arriving at once can't both count.
    @Modifying
    @Query(value = """
        INSERT INTO analytics.processed_events (event_hash, processed_on)
        VALUES (:eventHash, :processedOn)
        ON CONFLICT (event_hash) DO NOTHING
        """, nativeQuery = true)
    int markProcessed(@Param("eventHash") String eventHash, @Param("processedOn") LocalDate processedOn);

    // Adds one batch to the totals for its hour, creating the hour's row if it's the first.
    @Modifying
    @Query(value = """
        INSERT INTO analytics.hourly_totals (hour_start, cards_reviewed, cards_flagged, batches)
        VALUES (:hourStart, :cardsReviewed, :cardsFlagged, 1)
        ON CONFLICT (hour_start) DO UPDATE SET
            cards_reviewed = hourly_totals.cards_reviewed + EXCLUDED.cards_reviewed,
            cards_flagged = hourly_totals.cards_flagged + EXCLUDED.cards_flagged,
            batches = hourly_totals.batches + 1
        """, nativeQuery = true)
    void addToHour(@Param("hourStart") Instant hourStart,
                   @Param("cardsReviewed") int cardsReviewed,
                   @Param("cardsFlagged") int cardsFlagged);
}
