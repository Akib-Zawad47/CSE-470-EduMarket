package com.team.edumarket.repository;

import com.team.edumarket.model.NotificationBroadcast;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationBroadcastRepository extends JpaRepository<NotificationBroadcast, Long> {

    List<NotificationBroadcast> findAllByOrderByCreatedAtDesc();

    List<NotificationBroadcast> findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAsc(
            String status, LocalDateTime now);

    /**
     * Atomic status change: only succeeds (returns 1) if the broadcast is still in the
     * expected "from" status. This is how two threads (or the user clicking Cancel at
     * the same moment the job fires) can never both win.
     */
    @Modifying
    @Transactional
    @Query("UPDATE NotificationBroadcast b SET b.status = :to WHERE b.broadcastId = :id AND b.status = :from")
    int transition(@Param("id") Long id, @Param("from") String from, @Param("to") String to);

    /**
     * Atomically reschedules a SCHEDULED broadcast to fire immediately.
     * Returns 0 if another thread/admin already started, sent, or cancelled it.
     */
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE NotificationBroadcast b SET b.scheduledAt = :now WHERE b.broadcastId = :id AND b.status = 'SCHEDULED'")
    int scheduleNowIfScheduled(@Param("id") Long id, @Param("now") LocalDateTime now);

    /** On server start nothing can really be "SENDING" any more, so those jobs were interrupted. */
    @Modifying
    @Transactional
    @Query("UPDATE NotificationBroadcast b SET b.status = 'FAILED' WHERE b.status = 'SENDING'")
    int failInterruptedJobs();
}
