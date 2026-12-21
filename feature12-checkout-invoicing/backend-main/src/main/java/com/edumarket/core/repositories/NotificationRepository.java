package com.edumarket.core.repositories;

import com.edumarket.core.models.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndReadFlagFalse(Long userId);

    /** Marks one notification read, but only if it belongs to that user. Returns rows changed (0 or 1). */
    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.readFlag = true WHERE n.notificationId = :id AND n.userId = :userId")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.readFlag = true WHERE n.userId = :userId AND n.readFlag = false")
    int markAllRead(@Param("userId") Long userId);
}
