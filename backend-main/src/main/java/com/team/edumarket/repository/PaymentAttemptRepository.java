package com.team.edumarket.repository;

import com.team.edumarket.model.PaymentAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, Long> {

    Optional<PaymentAttempt> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentAttempt> findByTransactionRef(String transactionRef);

    Optional<PaymentAttempt> findByIntentId(String intentId);

    List<PaymentAttempt> findByStudentIdOrderByCreatedAtDesc(Long studentId);
}
