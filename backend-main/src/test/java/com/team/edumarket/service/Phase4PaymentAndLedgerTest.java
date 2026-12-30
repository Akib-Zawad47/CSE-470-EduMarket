package com.team.edumarket.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class Phase4PaymentAndLedgerTest {

    @Mock private CourseRepository courseRepository;
    @Mock private PromotionRepository promotionRepository;
    @Mock private StudentAccountRepository studentAccountRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private FunnelEventRepository funnelEventRepository;
    @Mock private InvoiceService invoiceService;
    @Mock private StudentRepository studentRepository;
    @Mock private PaymentAttemptRepository paymentAttemptRepository;
    @Mock private RewardPointTransactionRepository rewardPointTransactionRepository;
    @Mock private ReferralRepository referralRepository;
    @Mock private AffiliateRepository affiliateRepository;
    @Mock private AffiliateClickRepository affiliateClickRepository;
    @Mock private AffiliateCommissionRepository affiliateCommissionRepository;

    private ObjectMapper objectMapper;
    private StubbablePaymentGatewayService gatewayService;
    private CheckoutDiscountService checkoutDiscountService;
    private DiscountCalculationService discountCalculationService;
    private ReferralService referralService;
    private AffiliateTrackingService affiliateTrackingService;
    private CheckoutSettlementService settlementService;
    private CheckoutService checkoutService;

    static class StubbablePaymentGatewayService extends PaymentGatewayService {
        private HttpCallResponse nextPostResponse = new HttpCallResponse(200, "{}");
        private HttpCallResponse nextGetResponse = new HttpCallResponse(200, "{}");
        private int postCalls = 0;
        private int getCalls = 0;

        StubbablePaymentGatewayService(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        void setNextPostResponse(int code, String body) {
            this.nextPostResponse = new HttpCallResponse(code, body);
        }

        void setNextGetResponse(int code, String body) {
            this.nextGetResponse = new HttpCallResponse(code, body);
        }

        int getPostCalls() { return postCalls; }
        int getGetCalls() { return getCalls; }

        @Override
        protected HttpCallResponse sendFormPost(URI uri, Map<String, String> params) {
            postCalls++;
            return nextPostResponse;
        }

        @Override
        protected HttpCallResponse sendGet(URI uri) {
            getCalls++;
            return nextGetResponse;
        }
    }

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        gatewayService = new StubbablePaymentGatewayService(objectMapper);
        checkoutDiscountService = new CheckoutDiscountService(promotionRepository);
        discountCalculationService = new DiscountCalculationService(courseRepository, checkoutDiscountService);
        referralService = new ReferralService(referralRepository, studentRepository, rewardPointTransactionRepository);
        affiliateTrackingService = new AffiliateTrackingService(
                affiliateRepository, affiliateClickRepository, courseRepository, affiliateCommissionRepository
        );
        settlementService = new CheckoutSettlementService(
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
                objectMapper
        );
        checkoutService = new CheckoutService(
                courseRepository,
                promotionRepository,
                studentAccountRepository,
                enrollmentRepository,
                paymentRepository,
                funnelEventRepository,
                checkoutDiscountService,
                gatewayService,
                paymentAttemptRepository,
                settlementService
        );
    }

    @Test
    void checkoutServiceProcessCheckoutIsNotTransactionalWhileSettlementIsTransactional() throws Exception {
        Method processCheckout = CheckoutService.class.getMethod("processCheckout", CheckoutRequest.class);
        assertFalse(processCheckout.isAnnotationPresent(Transactional.class),
                "External gateway HTTP calls must run outside @Transactional");

        Method handleIpn = CheckoutService.class.getMethod("handleSslCommerzIpn", String.class, String.class, String.class);
        assertFalse(handleIpn.isAnnotationPresent(Transactional.class),
                "SSLCommerz Order Validation HTTP call must run outside @Transactional");

        Method settle = CheckoutSettlementService.class.getMethod(
                "settleVerifiedPayment", Long.class, CheckoutSettlementService.CheckoutCartSnapshot.class,
                String.class, String.class, String.class, String.class, String.class, String.class);
        assertTrue(settle.isAnnotationPresent(Transactional.class),
                "DB settlement must execute inside an atomic @Transactional boundary");
    }

    @Test
    void idempotencyKeyDeduplicatesRepeatCheckoutWithoutDoubleChargingOrDoubleDeductingPoints() {
        Course course = approvedCourse(1L, "Java Systems", new BigDecimal("100.00"));
        stubStudentRow(4L, "Tanvir", "tanvir@edumarket.test", 20);
        when(courseRepository.findAllById(List.of(1L))).thenReturn(List.of(course));
        when(enrollmentRepository.findByStudentId(4L)).thenReturn(List.of());
        when(promotionRepository.findActiveForCourse(eq(1L), any())).thenReturn(List.of());

        Map<String, PaymentAttempt> attemptsByKey = new HashMap<>();
        Map<Long, PaymentAttempt> attemptsById = new HashMap<>();
        AtomicLong attemptSeq = new AtomicLong(500L);
        when(paymentAttemptRepository.findByIdempotencyKey(any())).thenAnswer(inv -> Optional.ofNullable(attemptsByKey.get(inv.getArgument(0))));
        when(paymentAttemptRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(attemptsById.get(inv.getArgument(0))));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> {
            PaymentAttempt a = inv.getArgument(0);
            if (a.getAttemptId() == null) a.setAttemptId(attemptSeq.incrementAndGet());
            attemptsByKey.put(a.getIdempotencyKey(), a);
            attemptsById.put(a.getAttemptId(), a);
            return a;
        });

        stubSettlementPersistence(4L, 10, 1001L);

        // Initialize payment intent
        PaymentIntentRequest intentReq = new PaymentIntentRequest();
        intentReq.setStudentId(4L);
        intentReq.setCourseIds(List.of(1L));
        intentReq.setPointsToRedeem(10);
        intentReq.setPaymentMethod("Card");
        intentReq.setGatewayProvider("SANDBOX");
        PaymentIntentResponse intent = checkoutService.createPaymentIntent(intentReq);
        assertTrue(intent.success());

        CheckoutRequest checkoutReq = new CheckoutRequest();
        checkoutReq.setStudentId(4L);
        checkoutReq.setCourseIds(List.of(1L));
        checkoutReq.setPointsToRedeem(10);
        checkoutReq.setPaymentMethod("Card");
        checkoutReq.setIdempotencyKey("idem-key-123");
        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setPayerName("Tanvir Hasan");
        details.setPaymentToken("tok_sandbox_card_approve");
        details.setIntentId(intent.intentId());
        details.setGatewayProvider("SANDBOX");
        checkoutReq.setPaymentDetails(details);

        // First call charges & settles
        CheckoutResponse first = checkoutService.processCheckout(checkoutReq);
        assertTrue(first.success());
        assertEquals("PAID", first.paymentStatus());
        assertEquals(new BigDecimal("90.00"), first.totalPaid());
        assertEquals(1, first.invoices().size());

        // Verify invoice snapshot columns & race-free sequence were used
        ArgumentCaptor<Invoice> invoiceCaptor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository, times(1)).save(invoiceCaptor.capture());
        Invoice savedInv = invoiceCaptor.getValue();
        assertEquals("Java Systems", savedInv.getCourseTitle());
        assertEquals(new BigDecimal("100.00"), savedInv.getOriginalPrice());
        assertEquals(10, savedInv.getPointsRedeemed());
        assertEquals(new BigDecimal("10.00"), savedInv.getPointsDiscount());
        assertEquals("BDT", savedInv.getCurrency());
        verify(invoiceRepository, times(1)).nextInvoiceSequence();
        verify(studentRepository, times(1)).deductPoints(4L, 10);
        verify(rewardPointTransactionRepository, times(1)).save(argThat(tx ->
                tx.getDeltaPoints() == -10 && RewardPointTransaction.TYPE_CHECKOUT_REDEEM.equals(tx.getTxType())));

        // Second identical call with same idempotencyKey returns cached PAID result without charging again
        CheckoutResponse replay = checkoutService.processCheckout(checkoutReq);
        assertTrue(replay.success());
        assertEquals("PAID", replay.paymentStatus());
        assertEquals(first.transactionRef(), replay.transactionRef());
        assertEquals(1, replay.invoices().size());

        // Must STILL only have 1 payment save, 1 invoice save, and 1 point deduction!
        verify(paymentRepository, times(1)).save(any(Payment.class));
        verify(invoiceRepository, times(1)).save(any(Invoice.class));
        verify(studentRepository, times(1)).deductPoints(4L, 10);

        // Different student attempting to reuse the same idempotencyKey -> 403 FORBIDDEN
        CheckoutRequest hijacked = new CheckoutRequest();
        hijacked.setStudentId(99L);
        hijacked.setIdempotencyKey("idem-key-123");
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> checkoutService.processCheckout(hijacked));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void sslCommerzStaysPendingOnSessionCreationAndSettlesOnlyAfterVerifiedOrderValidation() {
        gatewayService.configureSslCommerz(true, true, "edumarket_store", "edumarket_secret");
        gatewayService.setNextPostResponse(200,
                "{\"status\":\"SUCCESS\",\"GatewayPageURL\":\"https://sandbox.sslcommerz.com/EasyCheckOut/test123\"}");

        Course course = approvedCourse(2L, "Data Engineering", new BigDecimal("250.00"));
        stubStudentRow(4L, "Tanvir", "tanvir@edumarket.test", 0);
        when(courseRepository.findAllById(List.of(2L))).thenReturn(List.of(course));
        when(enrollmentRepository.findByStudentId(4L)).thenReturn(List.of());
        when(promotionRepository.findActiveForCourse(eq(2L), any())).thenReturn(List.of());

        Map<Long, PaymentAttempt> attemptsById = new HashMap<>();
        Map<String, PaymentAttempt> attemptsByTranRef = new HashMap<>();
        AtomicLong seq = new AtomicLong(700L);
        when(paymentAttemptRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(attemptsById.get(inv.getArgument(0))));
        when(paymentAttemptRepository.findByTransactionRef(any())).thenAnswer(inv -> Optional.ofNullable(attemptsByTranRef.get(inv.getArgument(0))));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> {
            PaymentAttempt a = inv.getArgument(0);
            if (a.getAttemptId() == null) a.setAttemptId(seq.incrementAndGet());
            attemptsById.put(a.getAttemptId(), a);
            if (a.getTransactionRef() != null) attemptsByTranRef.put(a.getTransactionRef(), a);
            return a;
        });

        CheckoutRequest req = new CheckoutRequest();
        req.setStudentId(4L);
        req.setCourseIds(List.of(2L));
        req.setPaymentMethod("bKash");
        req.setIdempotencyKey("ssl-idem-1");
        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setGatewayProvider("SSLCOMMERZ");
        req.setPaymentDetails(details);

        // 1. Session creation MUST remain PENDING and MUST NOT create any PAID payment or enrollment
        CheckoutResponse sessionResp = checkoutService.processCheckout(req);
        assertFalse(sessionResp.success());
        assertEquals("PENDING", sessionResp.paymentStatus());
        assertEquals("https://sandbox.sslcommerz.com/EasyCheckOut/test123", sessionResp.gatewayPageUrl());
        assertNotNull(sessionResp.transactionRef());
        verify(paymentRepository, never()).save(any());
        verify(invoiceRepository, never()).save(any());

        String tranId = sessionResp.transactionRef();

        // 2. Spoofed / mismatched amount IPN MUST be rejected and keep payment NOT PAID
        gatewayService.setNextGetResponse(200,
                "{\"status\":\"VALID\",\"tran_id\":\"" + tranId + "\",\"amount\":\"10.00\",\"currency_type\":\"BDT\",\"bank_tran_id\":\"BANK1\"}");
        CheckoutResponse badAmount = checkoutService.handleSslCommerzIpn(tranId, "VAL_TAMPERED", "VALID");
        assertFalse(badAmount.success());
        assertEquals("VERIFICATION_FAILED", badAmount.paymentStatus());
        verify(paymentRepository, never()).save(any());

        // 3. Mismatched currency IPN MUST be rejected
        gatewayService.setNextGetResponse(200,
                "{\"status\":\"VALID\",\"tran_id\":\"" + tranId + "\",\"amount\":\"250.00\",\"currency_type\":\"EUR\",\"bank_tran_id\":\"BANK1\"}");
        CheckoutResponse badCurrency = checkoutService.handleSslCommerzIpn(tranId, "VAL_BAD_CURR", "VALID");
        assertFalse(badCurrency.success());
        assertEquals("VERIFICATION_FAILED", badCurrency.paymentStatus());
        verify(paymentRepository, never()).save(any());

        // 4. Non-VALID status MUST be rejected
        gatewayService.setNextGetResponse(200,
                "{\"status\":\"INVALID_TRANSACTION\",\"tran_id\":\"" + tranId + "\",\"amount\":\"250.00\",\"currency_type\":\"BDT\"}");
        CheckoutResponse badStatus = checkoutService.handleSslCommerzIpn(tranId, "VAL_BAD_STATUS", "VALID");
        assertFalse(badStatus.success());
        assertEquals("VERIFICATION_FAILED", badStatus.paymentStatus());
        verify(paymentRepository, never()).save(any());

        // 5. Verified IPN with exact status, tran_id, currency, and amount -> transitions PENDING -> PAID
        stubSettlementPersistence(4L, 0, 2002L);
        gatewayService.setNextGetResponse(200,
                "{\"status\":\"VALIDATED\",\"tran_id\":\"" + tranId + "\",\"amount\":\"250.00\",\"currency_type\":\"BDT\",\"bank_tran_id\":\"BANK99\",\"card_type\":\"BKASH\"}");

        CheckoutResponse verified = checkoutService.handleSslCommerzIpn(tranId, "VAL_OK_99", "VALID");
        assertTrue(verified.success());
        assertEquals("PAID", verified.paymentStatus());
        assertEquals(new BigDecimal("250.00"), verified.totalPaid());
        assertEquals(1, verified.invoices().size());
        verify(paymentRepository, times(1)).save(any(Payment.class));
        assertEquals(PaymentAttempt.STATUS_PAID, attemptsByTranRef.get(tranId).getStatus());
        assertEquals("VAL_OK_99", attemptsByTranRef.get(tranId).getValidationId());
    }

    @Test
    void zeroDollarCheckoutSettlesCleanlyWithoutCallingExternalGateways() {
        Course course = approvedCourse(3L, "Free Promo Course", new BigDecimal("50.00"));
        stubStudentRow(4L, "Tanvir", "tanvir@edumarket.test", 50);
        when(courseRepository.findAllById(List.of(3L))).thenReturn(List.of(course));
        when(enrollmentRepository.findByStudentId(4L)).thenReturn(List.of());
        when(promotionRepository.findActiveForCourse(eq(3L), any())).thenReturn(List.of());

        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> {
            PaymentAttempt a = inv.getArgument(0);
            if (a.getAttemptId() == null) a.setAttemptId(901L);
            return a;
        });
        when(paymentAttemptRepository.findById(901L)).thenReturn(Optional.empty());
        stubSettlementPersistence(4L, 0, 3003L);

        // Even with STRIPE or SSLCOMMERZ selected, $0.00 settles cleanly via Zero-Balance Settlement (0 HTTP calls)
        PaymentIntentRequest intentReq = new PaymentIntentRequest();
        intentReq.setStudentId(4L);
        intentReq.setCourseIds(List.of(3L));
        intentReq.setPointsToRedeem(50);
        intentReq.setPaymentMethod("Card");
        intentReq.setGatewayProvider("STRIPE");
        PaymentIntentResponse intent = checkoutService.createPaymentIntent(intentReq);
        assertTrue(intent.success());
        assertEquals("ZERO_BALANCE_READY", intent.status());
        assertEquals(new BigDecimal("0.00"), intent.amount());

        CheckoutRequest checkoutReq = new CheckoutRequest();
        checkoutReq.setStudentId(4L);
        checkoutReq.setCourseIds(List.of(3L));
        checkoutReq.setPointsToRedeem(50);
        checkoutReq.setPaymentMethod("Card");
        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setIntentId(intent.intentId());
        details.setGatewayProvider("STRIPE");
        checkoutReq.setPaymentDetails(details);

        CheckoutResponse response = checkoutService.processCheckout(checkoutReq);
        assertTrue(response.success());
        assertEquals("PAID", response.paymentStatus());
        assertEquals("Zero-Balance Settlement", response.gatewayProvider());
        assertEquals(new BigDecimal("0.00"), response.totalPaid());
        assertEquals(0, gatewayService.getPostCalls());
        assertEquals(0, gatewayService.getGetCalls());
    }

    @Test
    void rejectsCheckoutWhenCoursePriceChangesAfterIntentCreation() {
        Course course = approvedCourse(5L, "Cloud Native", new BigDecimal("200.00"));
        stubStudentRow(4L, "Tanvir", "tanvir@edumarket.test", 0);
        when(courseRepository.findAllById(List.of(5L))).thenReturn(List.of(course));
        when(enrollmentRepository.findByStudentId(4L)).thenReturn(List.of());
        when(promotionRepository.findActiveForCourse(eq(5L), any())).thenReturn(List.of());

        PaymentIntentRequest intentReq = new PaymentIntentRequest();
        intentReq.setStudentId(4L);
        intentReq.setCourseIds(List.of(5L));
        intentReq.setPaymentMethod("Card");
        intentReq.setGatewayProvider("SANDBOX");
        PaymentIntentResponse intent = checkoutService.createPaymentIntent(intentReq);
        assertTrue(intent.success());

        // Simulate concurrent Admin approving a staged revision that changes course price from 200 -> 250
        course.setPrice(new BigDecimal("250.00"));

        CheckoutRequest checkoutReq = new CheckoutRequest();
        checkoutReq.setStudentId(4L);
        checkoutReq.setCourseIds(List.of(5L));
        checkoutReq.setPaymentMethod("Card");
        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setPayerName("Tanvir");
        details.setPaymentToken("tok_sandbox_card_approve");
        details.setIntentId(intent.intentId());
        details.setGatewayProvider("SANDBOX");
        checkoutReq.setPaymentDetails(details);

        CheckoutResponse resp = checkoutService.processCheckout(checkoutReq);
        assertFalse(resp.success());
        assertEquals("PRICE_CHANGED", resp.paymentStatus());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void atomicRewardPointDeductionFailsWithConflictWhenConcurrentBalanceIsInsufficient() {
        when(studentRepository.deductPoints(4L, 50)).thenReturn(0);

        CheckoutSettlementService.CheckoutCartSnapshot snapshot = new CheckoutSettlementService.CheckoutCartSnapshot(
                4L, "Tanvir", "tanvir@edumarket.test",
                new BigDecimal("100.00"), BigDecimal.ZERO, 50, new BigDecimal("50.00"), new BigDecimal("50.00"),
                "USD", null,
                List.of(new CheckoutSettlementService.SnapshotLine(
                        1L, "Java", new BigDecimal("100.00"), BigDecimal.ZERO, 50,
                        new BigDecimal("50.00"), new BigDecimal("50.00"), null)),
                List.of()
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                settlementService.settleVerifiedPayment(null, snapshot, "Card", "SANDBOX", "TXN-1", "Card", "pi_1", null));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(paymentRepository, never()).save(any());
        verify(invoiceRepository, never()).save(any());
    }

    @Test
    void referralCompletionUsesAtomicConditionalUpdateToPreventDoubleCredit() {
        Referral ref = new Referral();
        ReflectionTestUtils.setField(ref, "referralId", 33L);
        ref.setReferrerId(10L);
        ref.setReferredId(20L);
        ref.setStatus(Referral.STATUS_PENDING);

        when(referralRepository.findByReferredIdAndStatus(20L, Referral.STATUS_PENDING)).thenReturn(Optional.of(ref));
        when(referralRepository.countPaidPayments(20L)).thenReturn(1L);
        // First call wins the conditional UPDATE (returns 1); second concurrent call sees 0 rows updated
        when(referralRepository.markCompletedIfPending(33L, BigDecimal.valueOf(ReferralService.REWARD_POINTS)))
                .thenReturn(1, 0);

        Student referrer = new Student();
        ReflectionTestUtils.setField(referrer, "userId", 10L);
        ReflectionTestUtils.setField(referrer, "rewardPoints", 150);
        when(studentRepository.findById(10L)).thenReturn(Optional.of(referrer));

        Optional<Referral> first = referralService.completeReferral(20L);
        Optional<Referral> second = referralService.completeReferral(20L);

        assertTrue(first.isPresent());
        assertTrue(second.isEmpty(), "Concurrent second completion must not double-credit");
        verify(studentRepository, times(1)).addPoints(10L, ReferralService.REWARD_POINTS);
        verify(rewardPointTransactionRepository, times(1)).save(argThat(tx ->
                tx.getStudentId().equals(10L)
                        && tx.getDeltaPoints().equals(ReferralService.REWARD_POINTS)
                        && RewardPointTransaction.TYPE_REFERRAL_BONUS.equals(tx.getTxType())));
    }

    @Test
    void affiliateAttributionSnapshotsTier1AndTier2AndBlocksSelfReferralAnd2NodeCycles() {
        // 1. Valid Tier-1 + Tier-2 hierarchy (parent 9 -> child 10, student 40)
        Affiliate parent = affiliate(9L, "PARENT10", new BigDecimal("10.00"), Affiliate.STATUS_APPROVED, null);
        Affiliate child = affiliate(10L, "CHILD08", new BigDecimal("8.00"), Affiliate.STATUS_APPROVED, 9L);
        AffiliateClick click = new AffiliateClick();
        ReflectionTestUtils.setField(click, "clickId", 77L);
        click.setAffiliateId(10L);
        click.setCourseId(1L);

        when(affiliateClickRepository.findById(77L)).thenReturn(Optional.of(click));
        when(affiliateClickRepository.existsByEnrollmentId(500L)).thenReturn(false);
        when(affiliateRepository.findById(10L)).thenReturn(Optional.of(child));
        when(affiliateRepository.findById(9L)).thenReturn(Optional.of(parent));
        when(affiliateCommissionRepository.existsByAffiliateIdAndPaymentIdAndTier(any(), any(), any())).thenReturn(false);
        when(affiliateCommissionRepository.save(any(AffiliateCommission.class))).thenAnswer(inv -> inv.getArgument(0));

        List<AffiliateCommission> snapshots = affiliateTrackingService.attributeAndSnapshotCommissions(
                40L, 1L, 500L, 600L, new BigDecimal("1000.00"), 77L
        );

        assertEquals(2, snapshots.size());
        // Tier-1: 8% of 1000 = 80.00
        assertEquals(10L, snapshots.get(0).getAffiliateId());
        assertEquals((short) 1, snapshots.get(0).getTier());
        assertEquals(new BigDecimal("80.00"), snapshots.get(0).getCommissionAmount());
        // Tier-2: (10% * 0.25 = 2.50%) of 1000 = 25.00
        assertEquals(9L, snapshots.get(1).getAffiliateId());
        assertEquals((short) 2, snapshots.get(1).getTier());
        assertEquals(new BigDecimal("25.00"), snapshots.get(1).getCommissionAmount());

        // 2. Self-referral (studentId == affiliateId == 10) MUST be blocked
        AffiliateClick selfClick = new AffiliateClick();
        ReflectionTestUtils.setField(selfClick, "clickId", 78L);
        selfClick.setAffiliateId(10L);
        selfClick.setCourseId(1L);
        when(affiliateClickRepository.findById(78L)).thenReturn(Optional.of(selfClick));
        when(affiliateClickRepository.existsByEnrollmentId(501L)).thenReturn(false);

        List<AffiliateCommission> selfResult = affiliateTrackingService.attributeAndSnapshotCommissions(
                10L, 1L, 501L, 601L, new BigDecimal("1000.00"), 78L
        );
        assertTrue(selfResult.isEmpty(), "Self-referral must produce zero commissions");
        assertNull(selfClick.getEnrollmentId());

        // 3. 2-node parent cycle (A -> B -> A) MUST NOT award Tier-2 commission
        Affiliate nodeA = affiliate(11L, "NODEA", new BigDecimal("10.00"), Affiliate.STATUS_APPROVED, 12L);
        Affiliate nodeB = affiliate(12L, "NODEB", new BigDecimal("10.00"), Affiliate.STATUS_APPROVED, 11L);
        AffiliateClick cycleClick = new AffiliateClick();
        ReflectionTestUtils.setField(cycleClick, "clickId", 79L);
        cycleClick.setAffiliateId(11L);
        cycleClick.setCourseId(1L);

        when(affiliateClickRepository.findById(79L)).thenReturn(Optional.of(cycleClick));
        when(affiliateClickRepository.existsByEnrollmentId(502L)).thenReturn(false);
        when(affiliateRepository.findById(11L)).thenReturn(Optional.of(nodeA));
        when(affiliateRepository.findById(12L)).thenReturn(Optional.of(nodeB));

        List<AffiliateCommission> cycleResult = affiliateTrackingService.attributeAndSnapshotCommissions(
                40L, 1L, 502L, 602L, new BigDecimal("1000.00"), 79L
        );
        assertEquals(1, cycleResult.size(), "2-node parent cycle must block Tier-2 override commission");
        assertEquals((short) 1, cycleResult.get(0).getTier());
    }

    @Test
    void discountCalculationServiceMatchesCheckoutDiscountServiceExactly() {
        Course c1 = approvedCourse(1L, "React Pro", new BigDecimal("199.995"));
        Course c2 = approvedCourse(2L, "Spring Pro", new BigDecimal("299.99"));
        Promotion bundle = new Promotion();
        ReflectionTestUtils.setField(bundle, "promotionId", 5L);
        bundle.setCourseId(1L);
        bundle.setCouponCode("BUNDLE50");
        bundle.setType(Promotion.TYPE_BUNDLE);
        bundle.setDiscountValue(new BigDecimal("50.00"));
        bundle.setStatus(Promotion.STATUS_ACTIVE);
        bundle.setStartDate(LocalDate.now().minusDays(1));
        bundle.setExpiryDate(LocalDate.now().plusDays(10));

        when(courseRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(c1, c2));
        when(promotionRepository.findActiveForCourse(eq(1L), any())).thenReturn(List.of(bundle));
        when(promotionRepository.findActiveForCourse(eq(2L), any())).thenReturn(List.of());

        // Leading/trailing whitespace in coupon code must be trimmed identically by both services
        PriceBreakdown pricingResult = discountCalculationService.calculate(4L, List.of(1L, 2L), "  bundle50  ");
        CheckoutDiscountService.DiscountEvaluation checkoutResult =
                checkoutDiscountService.evaluateCart(List.of(c1, c2), Set.of(), "  bundle50  ");

        assertEquals(checkoutResult.subtotal(), pricingResult.getSubtotal());
        assertEquals(checkoutResult.promotionDiscount(), pricingResult.getTotalDiscount());
        assertEquals(
                checkoutResult.subtotal().subtract(checkoutResult.promotionDiscount()),
                pricingResult.getTotal()
        );
    }

    @Test
    void phase4MigrationIsNonDestructiveAndCreatesRequiredLedgersAndIndexes() throws Exception {
        Path v4 = Path.of("..", "database", "migrations", "V4__phase4_payments_and_ledgers.sql");
        assertTrue(Files.exists(v4), "V4 migration file must exist");
        String sql = Files.readString(v4);
        String upper = sql.toUpperCase(Locale.ROOT);

        assertFalse(upper.contains("DROP TABLE"));
        assertFalse(upper.contains("TRUNCATE "));
        assertFalse(upper.contains("DELETE FROM "));
        assertFalse(upper.contains("ON DELETE CASCADE"), "Phase 4 migration must never use destructive ON DELETE CASCADE");

        assertTrue(sql.contains("CREATE SEQUENCE IF NOT EXISTS invoice_number_seq"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS payment_attempts"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS reward_point_transactions"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS affiliate_commissions"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS refunds"));
        assertTrue(sql.contains("ON DELETE RESTRICT"));
        assertTrue(sql.contains("uq_referrals_referred_id"));
        assertTrue(sql.contains("uq_affiliate_clicks_enrollment"));
    }

    private Course approvedCourse(Long id, String title, BigDecimal price) {
        Course c = new Course();
        c.setCourseId(id);
        c.setInstructorId(2L);
        c.setTitle(title);
        c.setPrice(price);
        c.setApprovalStatus(Course.APPROVAL_APPROVED);
        c.setIsActive(true);
        c.setDeletedAt(null);
        return c;
    }

    private Affiliate affiliate(Long id, String code, BigDecimal rate, String status, Long parentId) {
        Affiliate a = new Affiliate();
        a.setUserId(id);
        a.setReferralCode(code);
        a.setCommissionRate(rate);
        a.setStatus(status);
        a.setParentAffiliateId(parentId);
        return a;
    }

    private void stubStudentRow(Long studentId, String name, String email, int points) {
        StudentRowProjection row = mock(StudentRowProjection.class);
        lenient().when(row.getUserId()).thenReturn(studentId);
        lenient().when(row.getName()).thenReturn(name);
        lenient().when(row.getEmail()).thenReturn(email);
        lenient().when(row.getRewardPoints()).thenReturn(points);
        lenient().when(studentAccountRepository.findStudentRowById(studentId)).thenReturn(Optional.of(row));
    }

    private void stubSettlementPersistence(Long studentId, int remainingPointsAfter, Long invoiceId) {
        Student student = new Student();
        ReflectionTestUtils.setField(student, "userId", studentId);
        ReflectionTestUtils.setField(student, "rewardPoints", remainingPointsAfter);
        lenient().when(studentRepository.deductPoints(eq(studentId), anyInt())).thenReturn(1);
        lenient().when(studentRepository.findById(studentId)).thenReturn(Optional.of(student));
        lenient().when(enrollmentRepository.findByStudentIdAndCourseId(eq(studentId), any())).thenReturn(Optional.empty());
        lenient().when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> {
            Enrollment e = inv.getArgument(0);
            if (e.getEnrollmentId() == null) ReflectionTestUtils.setField(e, "enrollmentId", 800L);
            return e;
        });
        lenient().when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getPaymentId() == null) ReflectionTestUtils.setField(p, "paymentId", 900L);
            return p;
        });
        lenient().when(invoiceRepository.nextInvoiceSequence()).thenReturn(42L);
        lenient().when(invoiceRepository.existsByInvoiceNumber(any())).thenReturn(false);
        lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice i = inv.getArgument(0);
            i.setInvoiceId(invoiceId);
            return i;
        });
        lenient().when(invoiceService.getInvoice(invoiceId)).thenReturn(new InvoiceSummaryDto(
                invoiceId, "INV-2026-0042", 900L, 800L, studentId,
                "Tanvir", "tanvir@edumarket.test", "CSE", "Senior",
                1L, "Course", new BigDecimal("100.00"), BigDecimal.ZERO,
                null, null, "Card", "PAID", new BigDecimal("90.00"),
                LocalDate.now(), null
        ));
        lenient().when(referralRepository.findByReferredIdAndStatus(studentId, Referral.STATUS_PENDING))
                .thenReturn(Optional.empty());
    }
}
