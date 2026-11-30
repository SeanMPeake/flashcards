package com.flashcards.insights.repository;

import com.flashcards.insights.model.StudyBatch;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface StudyBatchRepository extends JpaRepository<StudyBatch, Long> {

    // One user's study sessions, most recent first: each session's batches added up
    // by the database (one row per session, not per batch). The Pageable sets how
    // many sessions to return. A session's batches normally all carry the same deck
    // name, which MAX returns. Known limit: if the deck is renamed in another tab
    // mid-session, MAX returns the alphabetically last name, not necessarily the newest
    // (taking the newest needs a more complex query; accepted as rare). Sessions that ended at the same moment are ordered by
    // session id, so the order (and which sessions fall within the limit) never changes
    // between requests.
    @Query("""
        SELECT b.sessionId AS sessionId,
               b.deckId AS deckId,
               MAX(b.deckName) AS deckName,
               MIN(b.occurredAt) AS startedAt,
               MAX(b.occurredAt) AS endedAt,
               SUM(b.cardsReviewed) AS cardsReviewed,
               SUM(b.cardsFlagged) AS cardsFlagged
        FROM StudyBatch b
        WHERE b.userId = :userId
        GROUP BY b.sessionId, b.deckId
        ORDER BY MAX(b.occurredAt) DESC, b.sessionId
        """)
    List<SessionTotals> findSessionTotals(@Param("userId") Long userId, Pageable pageable);

    // Stores a batch unless one with the same event id is already stored. Returns 1
    // if it was stored, 0 if it was a duplicate.
    //
    // The unique event_id decides in one atomic step: if the same event arrives twice
    // at once, the database stores the first and quietly skips the second. A "check if
    // it exists, then insert" in Java would leave a gap where both could get in.
    //
    // Known gap: the unit tests mock this repository, so this SQL is checked only live
    // (a duplicate published twice gave one row). At scale: an integration test against
    // a real Postgres (e.g. Testcontainers), so a renamed column or a lost unique
    // constraint fails the build instead of every insert at runtime.
    @Modifying
    @Transactional
    @Query(value = """
        INSERT INTO insights.study_batches
            (event_id, user_id, deck_id, deck_name, session_id, cards_reviewed, cards_flagged, occurred_at, received_at)
        VALUES
            (:eventId, :userId, :deckId, :deckName, :sessionId, :cardsReviewed, :cardsFlagged, :occurredAt, :receivedAt)
        ON CONFLICT (event_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfNew(@Param("eventId") String eventId,
                    @Param("userId") long userId,
                    @Param("deckId") long deckId,
                    @Param("deckName") String deckName,
                    @Param("sessionId") String sessionId,
                    @Param("cardsReviewed") int cardsReviewed,
                    @Param("cardsFlagged") int cardsFlagged,
                    @Param("occurredAt") Instant occurredAt,
                    @Param("receivedAt") Instant receivedAt);
}
