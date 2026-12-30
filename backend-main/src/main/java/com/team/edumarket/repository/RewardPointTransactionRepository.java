package com.team.edumarket.repository;

import com.team.edumarket.model.RewardPointTransaction;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardPointTransactionRepository extends JpaRepository<RewardPointTransaction, Long> {

    List<RewardPointTransaction> findByStudentIdOrderByCreatedAtDesc(Long studentId);
}
