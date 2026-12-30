package com.team.edumarket.service;

import com.team.edumarket.dto.CheckoutResponse;
import com.team.edumarket.dto.InvoiceSummaryDto;
import com.team.edumarket.model.Enrollment;
import com.team.edumarket.model.FunnelEvent;
import com.team.edumarket.model.Invoice;
import com.team.edumarket.model.Payment;
import com.team.edumarket.model.PaymentAttempt;
import com.team.edumarket.model.RewardPointTransaction;
import com.team.edumarket.model.Student;
import com.team.edumarket.repository.EnrollmentRepository;
import com.team.edumarket.repository.FunnelEventRepository;
import com.team.edumarket.repository.InvoiceRepository;
import com.team.edumarket.repository.PaymentAttemptRepository;
import com.team.edumarket.repository.PaymentRepository;
import com.team.edumarket.repository.RewardPointTransactionRepository;
import com.team.edumarket.repository.StudentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * Isolated transactional settlement service for checkout persistence.
 *
 * All external payment gateway HTTP calls live in {@link CheckoutService} / {@link PaymentGatewayService}
 * OUTSIDE database transactions; this service commits only short, atomic database transactions:
 *  - Pending attempt registration (idempotency_key)
 *  - Atomic reward-point deduction (conditional UPDATE) + reward_point_transactions ledger
 *  - Enrollment activation + PAID payment + race-free invoice_number_seq + historical invoice snapshots
 *  - Automatic referral completion (atomic PENDING -> SUCCESSFUL)
 *  - Automatic affiliate click attribution & Tier-1/Tier-2 commission snapshots
 */
@Service
public class CheckoutSettlementService {

    public record SnapshotLine(
            Long courseId,
            String title,
            BigDecimal originalPrice,
            BigDecimal promoDiscount,
            int pointsRedeemedShare,
            BigDecimal pointsDiscountShare,
            BigDecimal netAmount,
            Long promotionId
    ) {}

    public record CheckoutCartSnapshot(
            Long studentId,
            String studentName,
            String studentEmail,
            BigDecimal subtotal,
            BigDecimal promotionDiscount,
            int pointsRedeemed,
            BigDecimal pointsDiscount,
            BigDecimal finalTotal,
            String currency,
            Long affiliateClickId,
            List<SnapshotLine> items,
            List<Long> invoiceIds
    ) {
        public CheckoutCartSnapshot withInvoiceIds(List<Long> newInvoiceIds) {
            return new CheckoutCartSnapshot(
                    studentId, studentName, studentEmail, subtotal, promotionDiscount,
                    pointsRedeemed, pointsDiscount, finalTotal, currency, affiliateClickId,
                    items, newInvoiceIds
            );
        }
    }

    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final FunnelEventRepository funnelEventRepository;
    private final InvoiceService invoiceService;
    private final StudentRepository studentRepository;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final RewardPointTransactionRepository rewardPointTransactionRepository;
    private final ReferralService referralService;
    private final AffiliateTrackingService affiliateTrackingService;
    private final ObjectMapper objectMapper;
    private final LeadScoringService leadScoringService;

    @Autowired
    public CheckoutSettlementService(
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            FunnelEventRepository funnelEventRepository,
            InvoiceService invoiceService,
            StudentRepository studentRepository,
            PaymentAttemptRepository paymentAttemptRepository,
            RewardPointTransactionRepository rewardPointTransactionRepository,
            ReferralService referralService,
            AffiliateTrackingService affiliateTrackingService,
            ObjectMapper objectMapper,
            @Autowired(required = false) LeadScoringService leadScoringService
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.funnelEventRepository = funnelEventRepository;
        this.invoiceService = invoiceService;
        this.studentRepository = studentRepository;
        this.paymentAttemptRepository = paymentAttemptRepository;
        this.rewardPointTransactionRepository = rewardPointTransactionRepository;
        this.referralService = referralService;
        this.affiliateTrackingService = affiliateTrackingService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.leadScoringService = leadScoringService;
    }

    public CheckoutSettlementService(
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            FunnelEventRepository funnelEventRepository,
            InvoiceService invoiceService,
            StudentRepository studentRepository,
            PaymentAttemptRepository paymentAttemptRepository,
            RewardPointTransactionRepository rewardPointTransactionRepository,
            ReferralService referralService,
            AffiliateTrackingService affiliateTrackingService,
            ObjectMapper objectMapper
    ) {
        this(
                enrollmentRepository,
                paymentRepository,
                invoiceRepository,
                funnelEventRepository,
                invoiceService,
                studentRepository,
                paymentAttemptRepository,
                rewardPointTransactionRepository,
                referralService,
                affiliateTrackingService,
                objectMapper,
                null
        );
    }

    @Transactional
    public PaymentAttempt createPendingAttempt(
            String idempotencyKey,
            CheckoutCartSnapshot snapshot,
            String gatewayProvider,
            String intentId,
            String paymentMethod
    ) {
        if (paymentAttemptRepository == null) {
            return null;
        }
        PaymentAttempt attempt = new PaymentAttempt();
        attempt.setIdempotencyKey(truncate(idempotencyKey, 120));
        attempt.setStudentId(snapshot.studentId());
        attempt.setGatewayProvider(truncate(gatewayProvider != null ? gatewayProvider : "SANDBOX", 40));
        attempt.setIntentId(truncate(intentId, 120));
        attempt.setCurrency(truncate(snapshot.currency() != null ? snapshot.currency() : "BDT", 10));
        attempt.setExpectedAmount(snapshot.finalTotal().setScale(2, RoundingMode.HALF_UP));
        attempt.setPaymentMethod(truncate(paymentMethod != null ? paymentMethod : "Card", 30));
        attempt.setStatus(PaymentAttempt.STATUS_PENDING);
        attempt.setCartSnapshotJson(serializeSnapshot(snapshot));
        attempt.setCreatedAt(LocalDateTime.now());
        attempt.setUpdatedAt(LocalDateTime.now());
        return paymentAttemptRepository.save(attempt);
    }

    @Transactional
    public PaymentAttempt markAttemptPendingRedirect(
            Long attemptId,
            String transactionRef,
            String gatewayPageUrl,
            String gatewayProvider
    ) {
        if (attemptId == null || paymentAttemptRepository == null) {
            return null;
        }
        PaymentAttempt attempt = paymentAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment attempt not found."));
        attempt.setTransactionRef(transactionRef);
        attempt.setIntentId(transactionRef);
        attempt.setGatewayPageUrl(gatewayPageUrl);
        attempt.setGatewayProvider(gatewayProvider);
        attempt.setStatus(PaymentAttempt.STATUS_PENDING);
        attempt.setUpdatedAt(LocalDateTime.now());
        return paymentAttemptRepository.save(attempt);
    }

    @Transactional
    public void markAttemptValidationFailed(Long attemptId, String reason) {
        if (attemptId == null || paymentAttemptRepository == null) {
            return;
        }
        paymentAttemptRepository.findById(attemptId).ifPresent(attempt -> {
            if (PaymentAttempt.STATUS_PENDING.equals(attempt.getStatus())) {
                attempt.setStatus(PaymentAttempt.STATUS_FAILED);
                attempt.setFailureReason(reason);
                attempt.setUpdatedAt(LocalDateTime.now());
                paymentAttemptRepository.save(attempt);
            }
        });
    }

    @Transactional
    public void recordFailedAttempt(
            Long attemptId,
            CheckoutCartSnapshot snapshot,
            String method,
            String failureReason,
            String transactionRef,
            boolean recordPendingEnrollments
    ) {
        if (recordPendingEnrollments) {
            for (SnapshotLine item : snapshot.items()) {
                Enrollment enrollment = upsertEnrollment(
                        snapshot.studentId(), item.courseId(), Enrollment.STATUS_PENDING);

                Payment failed = new Payment();
                failed.setEnrollmentId(enrollment.getEnrollmentId());
                failed.setPromotionId(item.promotionId());
                failed.setAmount(item.netAmount());
                failed.setPaymentMethod(method);
                failed.setPaymentStatus(Payment.STATUS_FAILED);
                failed.setTransactionDate(LocalDateTime.now());
                paymentRepository.save(failed);

                saveFunnelEvent(snapshot.studentId(), item.courseId(), "ABANDON");
            }
            if (leadScoringService != null) {
                try {
                    leadScoringService.syncLeadAfterFunnelActivity(
                            snapshot.studentId(), snapshot.studentEmail(), snapshot.studentName(), "ABANDON");
                } catch (Exception ignored) {
                    // Lead sync must never roll back failed payment recording
                }
            }
        }

        if (attemptId != null && paymentAttemptRepository != null) {
            paymentAttemptRepository.findById(attemptId).ifPresent(attempt -> {
                attempt.setStatus(PaymentAttempt.STATUS_FAILED);
                attempt.setFailureReason(failureReason);
                if (transactionRef != null && !transactionRef.isBlank() && attempt.getTransactionRef() == null) {
                    attempt.setTransactionRef(transactionRef);
                }
                attempt.setUpdatedAt(LocalDateTime.now());
                paymentAttemptRepository.save(attempt);
            });
        }
    }

    /**
     * Atomically settles a verified payment inside one DB transaction:
     *  - Guards against duplicate settlement if the attempt is already PAID
     *  - Conditionally deducts reward points & logs reward_point_transactions
     *  - Activates enrollments, persists PAID payments, generates race-free invoice numbers + historical snapshots
     *  - Completes eligible student referral bonuses & snapshots affiliate Tier-1/Tier-2 commissions
     */
    @Transactional
    public CheckoutResponse settleVerifiedPayment(
            Long attemptId,
            CheckoutCartSnapshot snapshot,
            String normalizedMethod,
            String gatewayProvider,
            String transactionRef,
            String maskedSource,
            String intentId,
            String validationId
    ) {
        PaymentAttempt attempt = null;
        if (attemptId != null && paymentAttemptRepository != null) {
            attempt = paymentAttemptRepository.findById(attemptId).orElse(null);
            if (attempt != null && PaymentAttempt.STATUS_PAID.equals(attempt.getStatus())) {
                return buildIdempotentPaidResponse(attempt);
            }
        }

        // 1. Atomic conditional reward-point deduction
        int remainingPoints = 0;
        if (snapshot.pointsRedeemed() > 0) {
            if (studentRepository == null) {
                throw new IllegalStateException("StudentRepository is required to deduct reward points.");
            }
            int deducted = studentRepository.deductPoints(snapshot.studentId(), snapshot.pointsRedeemed());
            if (deducted == 0) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient reward points balance (points changed concurrently). Please refresh your cart."
                );
            }
            remainingPoints = studentRepository.findById(snapshot.studentId())
                    .map(Student::getRewardPoints)
                    .orElse(0);

            if (rewardPointTransactionRepository != null) {
                RewardPointTransaction tx = new RewardPointTransaction();
                tx.setStudentId(snapshot.studentId());
                tx.setDeltaPoints(-snapshot.pointsRedeemed());
                tx.setBalanceAfter(remainingPoints);
                tx.setTxType(RewardPointTransaction.TYPE_CHECKOUT_REDEEM);
                tx.setReferenceType("PAYMENT_ATTEMPT");
                tx.setReferenceId(attemptId);
                tx.setNotes("Redeemed during verified checkout (" + transactionRef + ")");
                rewardPointTransactionRepository.save(tx);
            }
        } else if (studentRepository != null) {
            remainingPoints = studentRepository.findById(snapshot.studentId())
                    .map(Student::getRewardPoints)
                    .orElse(0);
        }

        // 2. Enrollments, PAID Payments, Race-Free Invoice Numbers + Historical Snapshots, Affiliate Commissions
        int year = LocalDate.now().getYear();
        List<Long> createdInvoiceIds = new ArrayList<>();
        List<InvoiceSummaryDto> fallbackInvoiceDtos = new ArrayList<>();
        String currency = snapshot.currency() != null ? snapshot.currency() : "BDT";
        String safeMethod = truncate(normalizedMethod != null ? normalizedMethod : "Card", 30);

        for (SnapshotLine item : snapshot.items()) {
            Enrollment enrollment = upsertEnrollment(
                    snapshot.studentId(), item.courseId(), Enrollment.STATUS_ACTIVE);

            LocalDateTime txTime = LocalDateTime.now();
            Payment payment = new Payment();
            payment.setEnrollmentId(enrollment.getEnrollmentId());
            payment.setPromotionId(item.promotionId());
            payment.setAmount(item.netAmount());
            payment.setPaymentMethod(safeMethod);
            payment.setPaymentStatus(Payment.STATUS_PAID);
            payment.setTransactionDate(txTime);
            payment = paymentRepository.save(payment);

            long seq = nextInvoiceSequence();
            Invoice invoice = new Invoice();
            invoice.setPaymentId(payment.getPaymentId());
            invoice.setInvoiceNumber(formatUniqueInvoiceNumber(year, seq));
            invoice.setTotalAmount(item.netAmount());
            invoice.setIssueDate(LocalDate.now());
            invoice.setCurrency(truncate(currency, 10));
            invoice.setOriginalPrice(item.originalPrice());
            invoice.setPromoDiscount(item.promoDiscount());
            invoice.setPointsRedeemed(item.pointsRedeemedShare());
            invoice.setPointsDiscount(item.pointsDiscountShare());
            invoice.setCourseTitle(truncate(item.title(), 200));
            invoice = invoiceRepository.save(invoice);
            createdInvoiceIds.add(invoice.getInvoiceId());
            fallbackInvoiceDtos.add(new InvoiceSummaryDto(
                    invoice.getInvoiceId(),
                    invoice.getInvoiceNumber(),
                    payment.getPaymentId(),
                    enrollment.getEnrollmentId(),
                    snapshot.studentId(),
                    snapshot.studentName(),
                    snapshot.studentEmail(),
                    "",
                    "",
                    item.courseId(),
                    item.title(),
                    item.originalPrice(),
                    item.promoDiscount(),
                    null,
                    null,
                    safeMethod,
                    Payment.STATUS_PAID,
                    item.netAmount(),
                    invoice.getIssueDate(),
                    txTime
            ));

            saveFunnelEvent(snapshot.studentId(), item.courseId(), "PURCHASE");

            if (affiliateTrackingService != null && snapshot.affiliateClickId() != null) {
                affiliateTrackingService.attributeAndSnapshotCommissions(
                        snapshot.studentId(),
                        item.courseId(),
                        enrollment.getEnrollmentId(),
                        payment.getPaymentId(),
                        item.netAmount(),
                        snapshot.affiliateClickId()
                );
            }
        }

        // 3. Automatic referral completion (atomic PENDING -> SUCCESSFUL)
        if (referralService != null) {
            referralService.completeReferral(snapshot.studentId());
        }

        // 3b. Automatic lead scoring sync & stage promotion to ENROLLED upon verified purchase
        if (leadScoringService != null) {
            try {
                leadScoringService.syncLeadAfterFunnelActivity(
                        snapshot.studentId(), snapshot.studentEmail(), snapshot.studentName(), "PURCHASE");
            } catch (Exception ignored) {
                // Lead sync must never fail a verified payment settlement
            }
        }

        // 4. Mark payment_attempts PAID and persist generated invoice IDs for idempotency replays
        if (attempt != null && paymentAttemptRepository != null) {
            CheckoutCartSnapshot finalizedSnapshot = snapshot.withInvoiceIds(createdInvoiceIds);
            attempt.setStatus(PaymentAttempt.STATUS_PAID);
            attempt.setGatewayProvider(truncate(gatewayProvider != null ? gatewayProvider : "SANDBOX", 40));
            attempt.setTransactionRef(truncate(transactionRef, 120));
            if (intentId != null && !intentId.isBlank()) {
                attempt.setIntentId(truncate(intentId, 120));
            }
            attempt.setValidationId(truncate(validationId, 120));
            attempt.setCartSnapshotJson(serializeSnapshot(finalizedSnapshot));
            attempt.setCompletedAt(LocalDateTime.now());
            attempt.setUpdatedAt(LocalDateTime.now());
            paymentAttemptRepository.save(attempt);
        }

        invoiceRepository.flush();
        List<InvoiceSummaryDto> invoiceDtos = new ArrayList<>(createdInvoiceIds.size());
        for (int i = 0; i < createdInvoiceIds.size(); i++) {
            Long invId = createdInvoiceIds.get(i);
            try {
                invoiceDtos.add(invoiceService.getInvoice(invId));
            } catch (Exception ex) {
                invoiceDtos.add(fallbackInvoiceDtos.get(i));
            }
        }

        return new CheckoutResponse(
                true,
                Payment.STATUS_PAID,
                transactionRef,
                "Payment successful! Enrollments activated and PDF invoices generated.",
                maskedSource,
                snapshot.subtotal(),
                snapshot.promotionDiscount(),
                snapshot.pointsRedeemed(),
                snapshot.pointsDiscount(),
                snapshot.finalTotal(),
                remainingPoints,
                List.of(),
                invoiceDtos,
                gatewayProvider,
                intentId
        );
    }

    public CheckoutResponse buildIdempotentPaidResponse(PaymentAttempt attempt) {
        CheckoutCartSnapshot snapshot = deserializeSnapshot(attempt.getCartSnapshotJson());
        List<InvoiceSummaryDto> invoices = snapshot != null && snapshot.invoiceIds() != null
                ? snapshot.invoiceIds().stream().map(invoiceService::getInvoice).toList()
                : List.of();
        int remainingPoints = studentRepository != null
                ? studentRepository.findById(attempt.getStudentId()).map(Student::getRewardPoints).orElse(0)
                : 0;
        return new CheckoutResponse(
                true,
                Payment.STATUS_PAID,
                attempt.getTransactionRef(),
                "Idempotent replay: payment already confirmed and invoices generated.",
                attempt.getPaymentMethod(),
                snapshot != null ? snapshot.subtotal() : attempt.getExpectedAmount(),
                snapshot != null ? snapshot.promotionDiscount() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                snapshot != null ? snapshot.pointsRedeemed() : 0,
                snapshot != null ? snapshot.pointsDiscount() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                attempt.getExpectedAmount(),
                remainingPoints,
                List.of(),
                invoices,
                attempt.getGatewayProvider(),
                attempt.getIntentId()
        );
    }

    public CheckoutCartSnapshot deserializeSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, CheckoutCartSnapshot.class);
        } catch (Exception ex) {
            return null;
        }
    }

    public String serializeSnapshot(CheckoutCartSnapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize checkout snapshot.", ex);
        }
    }

    private long nextInvoiceSequence() {
        Long seq = invoiceRepository.nextInvoiceSequence();
        if (seq != null && seq > 0) {
            return seq;
        }
        return Optional.ofNullable(invoiceRepository.findMaxInvoiceId()).orElse(0L) + 1L;
    }

    private Enrollment upsertEnrollment(Long studentId, Long courseId, String targetStatus) {
        Enrollment enrollment = enrollmentRepository
                .findByStudentIdAndCourseId(studentId, courseId)
                .orElseGet(() -> {
                    Enrollment created = new Enrollment();
                    created.setStudentId(studentId);
                    created.setCourseId(courseId);
                    return created;
                });
        enrollment.setStatus(targetStatus);
        enrollment.setEnrolledDate(LocalDate.now());
        return enrollmentRepository.save(enrollment);
    }

    private void saveFunnelEvent(Long userId, Long courseId, String eventType) {
        FunnelEvent event = new FunnelEvent();
        event.setUserId(userId);
        event.setCourseId(courseId);
        event.setEventType(eventType);
        funnelEventRepository.save(event);
    }

    private String formatUniqueInvoiceNumber(int year, long seq) {
        String candidate = String.format("INV-%d-%04d", year, seq);
        if (!invoiceRepository.existsByInvoiceNumber(candidate)) {
            return candidate;
        }
        return "INV-" + year + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
