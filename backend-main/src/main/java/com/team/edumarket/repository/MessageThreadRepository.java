package com.team.edumarket.repository;

import com.team.edumarket.model.MessageThread;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageThreadRepository extends JpaRepository<MessageThread, Long> {

    @Query("""
            SELECT t FROM MessageThread t
            JOIN FETCH t.startedBy
            JOIN FETCH t.recipient
            WHERE t.startedBy.userId = :userId OR t.recipient.userId = :userId
            ORDER BY t.createdAt DESC
            """)
    List<MessageThread> findAllByParticipant(@Param("userId") Long userId);

    @Query("""
            SELECT t FROM MessageThread t
            JOIN FETCH t.startedBy
            JOIN FETCH t.recipient
            WHERE (t.startedBy.userId = :userA AND t.recipient.userId = :userB)
               OR (t.startedBy.userId = :userB AND t.recipient.userId = :userA)
            """)
    Optional<MessageThread> findBetweenUsers(@Param("userA") Long userA, @Param("userB") Long userB);
}
