package com.team.edumarket.service;

import com.team.edumarket.model.RewardPointTransaction;
import com.team.edumarket.model.Student;
import com.team.edumarket.repository.RewardPointTransactionRepository;
import com.team.edumarket.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RewardService {

    private final StudentRepository studentRepository;
    private final RewardPointTransactionRepository rewardPointTransactionRepository;

    @Autowired
    public RewardService(
            StudentRepository studentRepository,
            RewardPointTransactionRepository rewardPointTransactionRepository
    ) {
        this.studentRepository = studentRepository;
        this.rewardPointTransactionRepository = rewardPointTransactionRepository;
    }

    public RewardService(StudentRepository studentRepository) {
        this(studentRepository, null);
    }

    public int getBalance(Long studentId) {
        return studentRepository.findById(studentId)
                .map(Student::getRewardPoints)
                .orElseThrow(() -> new IllegalArgumentException("Student not found"));
    }

    @Transactional
    public int redeem(Long studentId, int points) {
        if (points <= 0) {
            throw new IllegalArgumentException("Points must be greater than 0");
        }
        getBalance(studentId);
        int updated = studentRepository.deductPoints(studentId, points);
        if (updated == 0) {
            throw new IllegalArgumentException("Not enough reward points");
        }
        int remaining = getBalance(studentId);
        if (rewardPointTransactionRepository != null) {
            RewardPointTransaction tx = new RewardPointTransaction();
            tx.setStudentId(studentId);
            tx.setDeltaPoints(-points);
            tx.setBalanceAfter(remaining);
            tx.setTxType(RewardPointTransaction.TYPE_MANUAL_REDEEM);
            tx.setReferenceType("REWARD");
            tx.setNotes("Manual reward point redemption");
            rewardPointTransactionRepository.save(tx);
        }
        return remaining;
    }
}
