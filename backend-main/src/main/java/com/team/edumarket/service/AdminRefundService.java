package com.team.edumarket.service;

import com.team.edumarket.dto.RefundResponseDto;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Executes Admin refunds atomically against the Phase 4 financial ledgers:
 *  - Marks payment REFUNDED and enrollment CANCELLED
 *  - Persists an immutable Refund ledger entry
 *  - Restores redeemed reward points (if any) via REFUND_RESTORE in reward_point_transactions
 *  - Reverses earned affiliate_commissions for the refunded payment
 *  - Records PAYMENT_REFUNDED in admin_audit_logs
 */
@Service
public class AdminRefundService {

    private final PaymentRepository paymentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final InvoiceRepository invoiceRepository;
    private final StudentRepository studentRepository;
    private final RewardPointTransactionRepository rewardPointTransactionRepository;
    private final AffiliateCommissionRepository affiliateCommissionRepository;
    private final RefundRepository refundRepository;
    private final AdminAuditLogRepository auditLogRepository;

    public AdminRefundService(
            PaymentRepository paymentRepository,
            EnrollmentRepository enrollmentRepository,
            InvoiceRepository invoiceRepository,
            StudentRepository studentRepository,
            RewardPointTransactionRepository rewardPointTransactionRepository,
            AffiliateCommissionRepository affiliateCommissionRepository,
            RefundRepository refundRepository,
            AdminAuditLogRepository auditLogRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.invoiceRepository = invoiceRepository;
        this.studentRepository = studentRepository;
        this.rewardPointTransactionRepository = rewardPointTransactionRepository;
        this.affiliateCommissionRepository = affiliateCommissionRepository;
        this.refundRepository = refundRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public List<Refund> listRefunds() {
        return refundRepository.findAll();
    }

    @Transactional
    public RefundResponseDto processRefund(Long paymentId, Long adminUserId, String reason) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found: " + paymentId));

        if (!Payment.STATUS_PAID.equalsIgnoreCase(payment.getPaymentStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only PAID payments can be refunded (current status: " + payment.getPaymentStatus() + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        String cleanReason = (reason == null || reason.isBlank())
                ? "Refund processed by administrator."
                : reason.trim();

        // 1. Mark payment REFUNDED
        payment.setPaymentStatus(Payment.STATUS_REFUNDED);
        paymentRepository.save(payment);

        // 2. Cancel linked enrollment
        Long studentId = null;
        Enrollment enrollment = enrollmentRepository.findById(payment.getEnrollmentId()).orElse(null);
        if (enrollment != null) {
            studentId = enrollment.getStudentId();
            enrollment.setStatus(Enrollment.STATUS_CANCELLED);
            enrollmentRepository.save(enrollment);
        }

        // 3. Record refund ledger entry
        Refund refund = new Refund();
        refund.setPaymentId(paymentId);
        refund.setAmount(payment.getAmount() != null ? payment.getAmount() : BigDecimal.ZERO);
        refund.setReason(cleanReason);
        refund.setStatus(Refund.STATUS_PROCESSED);
        refund.setProcessedBy(adminUserId);
        refund.setCreatedAt(now);
        refund.setProcessedAt(now);
        refund = refundRepository.save(refund);

        // 4. Restore redeemed reward points via REFUND_RESTORE ledger entry
        int restoredPoints = 0;
        Invoice invoice = invoiceRepository.findByPaymentId(paymentId).orElse(null);
        if (studentId != null && invoice != null && invoice.getPointsRedeemed() != null && invoice.getPointsRedeemed() > 0) {
            restoredPoints = invoice.getPointsRedeemed();
            studentRepository.addPoints(studentId, restoredPoints);
            int balanceAfter = studentRepository.findById(studentId)
                    .map(Student::getRewardPoints)
                    .orElse(restoredPoints);

            RewardPointTransaction tx = new RewardPointTransaction();
            tx.setStudentId(studentId);
            tx.setDeltaPoints(restoredPoints);
            tx.setBalanceAfter(balanceAfter);
            tx.setTxType(RewardPointTransaction.TYPE_REFUND_RESTORE);
            tx.setReferenceType("REFUND");
            tx.setReferenceId(refund.getRefundId());
            tx.setNotes("Restored points from refunded payment #" + paymentId);
            rewardPointTransactionRepository.save(tx);
        }

        // 5. Reverse earned affiliate commissions for this payment
        int reversedCount = 0;
        List<AffiliateCommission> commissions = affiliateCommissionRepository.findByPaymentId(paymentId);
        for (AffiliateCommission comm : commissions) {
            if (!AffiliateCommission.STATUS_REVERSED.equalsIgnoreCase(comm.getStatus())) {
                comm.setStatus(AffiliateCommission.STATUS_REVERSED);
                affiliateCommissionRepository.save(comm);
                reversedCount++;
            }
        }

        // 6. Write admin audit trail
        AdminAuditLog audit = new AdminAuditLog();
        audit.setAdminUserId(adminUserId);
        audit.setAction("PAYMENT_REFUNDED");
        audit.setTargetType("PAYMENT");
        audit.setTargetId(paymentId);
        audit.setPreviousState(Payment.STATUS_PAID);
        audit.setNewState(Payment.STATUS_REFUNDED);
        audit.setReason(cleanReason + " (restoredPoints=" + restoredPoints + ", reversedCommissions=" + reversedCount + ")");
        auditLogRepository.save(audit);

        return new RefundResponseDto(
                refund.getRefundId(),
                paymentId,
                payment.getEnrollmentId(),
                studentId,
                refund.getAmount(),
                restoredPoints,
                reversedCount,
                refund.getStatus(),
                cleanReason,
                adminUserId,
                now
        );
    }
}
