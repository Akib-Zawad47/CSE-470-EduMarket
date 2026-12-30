package com.team.edumarket.service;

import com.team.edumarket.model.Referral;
import com.team.edumarket.model.RewardPointTransaction;
import com.team.edumarket.model.Student;
import com.team.edumarket.repository.ReferralRepository;
import com.team.edumarket.repository.RewardPointTransactionRepository;
import com.team.edumarket.repository.StudentRepository;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReferralService {

    public static final int REWARD_POINTS = 50;
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final ReferralRepository referralRepository;
    private final StudentRepository studentRepository;
    private final RewardPointTransactionRepository rewardPointTransactionRepository;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public ReferralService(
            ReferralRepository referralRepository,
            StudentRepository studentRepository,
            RewardPointTransactionRepository rewardPointTransactionRepository
    ) {
        this.referralRepository = referralRepository;
        this.studentRepository = studentRepository;
        this.rewardPointTransactionRepository = rewardPointTransactionRepository;
    }

    public ReferralService(
            ReferralRepository referralRepository,
            StudentRepository studentRepository
    ) {
        this(referralRepository, studentRepository, null);
    }

    @Transactional
    public Referral generateCode(Long studentId) {
        requireStudent(studentId);
        return referralRepository
                .findFirstByReferrerIdAndReferredIdIsNullAndStatus(studentId, Referral.STATUS_PENDING)
                .orElseGet(() -> {
                    Referral referral = new Referral();
                    referral.setReferrerId(studentId);
                    referral.setReferralCode(newUniqueCode());
                    return referralRepository.save(referral);
                });
    }

    @Transactional
    public Referral applyCode(String code, Long studentId) {
        requireStudent(studentId);

        Referral referral = referralRepository.findByReferralCode(code.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Referral code not found"));

        if (!Referral.STATUS_PENDING.equals(referral.getStatus()) || referral.getReferredId() != null) {
            throw new IllegalArgumentException("This referral code has already been used or has expired");
        }
        if (referral.getReferrerId().equals(studentId)) {
            throw new IllegalArgumentException("You cannot use your own referral code");
        }
        if (referralRepository.existsByReferredId(studentId)) {
            throw new IllegalArgumentException("You have already used a referral code");
        }
        if (referralRepository.countPaidPayments(studentId) > 0) {
            throw new IllegalArgumentException("Referral codes are only for students who have not bought a course yet");
        }

        referral.setReferredId(studentId);
        return referralRepository.save(referral);
    }

    /**
     * Atomically transitions a PENDING referral to SUCCESSFUL and credits the referrer's reward points.
     * Uses a conditional DB UPDATE (WHERE status = 'PENDING') so concurrent calls can never double-credit.
     */
    @Transactional
    public Optional<Referral> completeReferral(Long studentId) {
        Optional<Referral> pending =
                referralRepository.findByReferredIdAndStatus(studentId, Referral.STATUS_PENDING);

        if (pending.isEmpty() || referralRepository.countPaidPayments(studentId) == 0) {
            return Optional.empty();
        }

        Referral referral = pending.get();
        BigDecimal rewardAmount = BigDecimal.valueOf(REWARD_POINTS);
        int updated = referralRepository.markCompletedIfPending(referral.getReferralId(), rewardAmount);
        if (updated != 1) {
            // Another transaction already completed this referral; never double-credit.
            return Optional.empty();
        }

        referral.setStatus(Referral.STATUS_SUCCESSFUL);
        referral.setRewardAmount(rewardAmount);

        studentRepository.addPoints(referral.getReferrerId(), REWARD_POINTS);

        if (rewardPointTransactionRepository != null) {
            int balanceAfter = studentRepository.findById(referral.getReferrerId())
                    .map(Student::getRewardPoints)
                    .orElse(REWARD_POINTS);
            RewardPointTransaction tx = new RewardPointTransaction();
            tx.setStudentId(referral.getReferrerId());
            tx.setDeltaPoints(REWARD_POINTS);
            tx.setBalanceAfter(balanceAfter);
            tx.setTxType(RewardPointTransaction.TYPE_REFERRAL_BONUS);
            tx.setReferenceType("REFERRAL");
            tx.setReferenceId(referral.getReferralId());
            tx.setNotes("Referral bonus for student #" + studentId + " completing first paid enrollment");
            rewardPointTransactionRepository.save(tx);
        }

        return Optional.of(referral);
    }

    public List<Referral> findMine(Long studentId) {
        requireStudent(studentId);
        return referralRepository.findByReferrerIdOrderByReferralDateDesc(studentId);
    }

    private void requireStudent(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new IllegalArgumentException("Student not found");
        }
    }

    private String newUniqueCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("REF");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            code = sb.toString();
        } while (referralRepository.existsByReferralCode(code));
        return code;
    }
}
