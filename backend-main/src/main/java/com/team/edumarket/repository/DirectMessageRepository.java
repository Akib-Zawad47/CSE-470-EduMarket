package com.team.edumarket.repository;

import com.team.edumarket.model.DirectMessage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {

    @Query("""
            SELECT m FROM DirectMessage m
            JOIN FETCH m.sender
            WHERE m.thread.threadId = :threadId
            ORDER BY m.sentAt ASC, m.messageId ASC
            """)
    List<DirectMessage> findByThreadIdOrderBySentAtAsc(@Param("threadId") Long threadId);

    Optional<DirectMessage> findTopByThread_ThreadIdOrderBySentAtDescMessageIdDesc(Long threadId);

    long countByThread_ThreadIdAndSender_UserIdNotAndIsReadFalse(Long threadId, Long currentUserId);

    @Modifying
    @Query("""
            UPDATE DirectMessage m
            SET m.isRead = true
            WHERE m.thread.threadId = :threadId
              AND m.sender.userId <> :readerUserId
              AND m.isRead = false
            """)
    int markThreadMessagesAsRead(@Param("threadId") Long threadId, @Param("readerUserId") Long readerUserId);
}
