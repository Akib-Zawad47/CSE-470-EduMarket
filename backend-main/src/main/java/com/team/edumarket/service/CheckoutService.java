package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import com.team.edumarket.service.CheckoutDiscountService.DiscountEvaluation;
import com.team.edumarket.service.CheckoutSettlementService.CheckoutCartSnapshot;
import com.team.edumarket.service.CheckoutSettlementService.SnapshotLine;
import com.team.edumarket.service.PaymentGatewayService.GatewayResult;
import com.team.edumarket.service.PaymentGatewayService.SslCommerzVerificationResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * Orchestrates cart validation, payment intent initialization, external payment authorization,
 * SSLCommerz server-side IPN validation, and idempotent settlement.
 *
 * IMPORTANT: {@link #processCheckout} and SSLCommerz verification methods are intentionally NOT
 * {@code @Transactional} so external gateway HTTP calls never hold open database connections.
 * All DB writes are isolated in short atomic transactions inside {@link CheckoutSettlementService}.
 */
@Service
public class CheckoutService {

    private final CourseRepository courseRepository;
    private final PromotionRepository promotionRepository;
    private final StudentAccountRepository studentAccountRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final FunnelEventRepository funnelEventRepository;
    private final CheckoutDiscountService discountService;
    private final PaymentGatewayService paymentGatewayService;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final CheckoutSettlementService settlementService;
    private final LeadScoringService leadScoringService;

    @Autowired
    public CheckoutService(
            CourseRepository courseRepository,
            PromotionRepository promotionRepository,
            StudentAccountRepository studentAccountRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            FunnelEventRepository funnelEventRepository,
            CheckoutDiscountService discountService,
            PaymentGatewayService paymentGatewayService,
            PaymentAttemptRepository paymentAttemptRepository,
            CheckoutSettlementService settlementService,
            @Autowired(required = false) LeadScoringService leadScoringService
    ) {
        this.courseRepository = courseRepository;
        this.promotionRepository = promotionRepository;
        this.studentAccountRepository = studentAccountRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.funnelEventRepository = funnelEventRepository;
        this.discountService = discountService;
        this.paymentGatewayService = paymentGatewayService;
        this.paymentAttemptRepository = paymentAttemptRepository;
        this.settlementService = settlementService;
        this.leadScoringService = leadScoringService;
    }

    public CheckoutService(
            CourseRepository courseRepository,
            PromotionRepository promotionRepository,
            StudentAccountRepository studentAccountRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            FunnelEventRepository funnelEventRepository,
            CheckoutDiscountService discountService,
            PaymentGatewayService paymentGatewayService,
            PaymentAttemptRepository paymentAttemptRepository,
            CheckoutSettlementService settlementService
    ) {
        this(
                courseRepository,
                promotionRepository,
                studentAccountRepository,
                enrollmentRepository,
                paymentRepository,
                funnelEventRepository,
                discountService,
                paymentGatewayService,
                paymentAttemptRepository,
                settlementService,
                null
        );
    }

    /**
     * Backwards-compatible constructor used by existing unit tests.
     */
    public CheckoutService(
            CourseRepository courseRepository,
            PromotionRepository promotionRepository,
            StudentAccountRepository studentAccountRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            FunnelEventRepository funnelEventRepository,
            CheckoutDiscountService discountService,
            PaymentGatewayService paymentGatewayService,
            InvoiceService invoiceService
    ) {
        this(
                courseRepository,
                promotionRepository,
                studentAccountRepository,
                enrollmentRepository,
                paymentRepository,
                funnelEventRepository,
                discountService,
                paymentGatewayService,
                null,
                new CheckoutSettlementService(
                        enrollmentRepository,
                        paymentRepository,
                        invoiceRepository,
                        funnelEventRepository,
                        invoiceService,
                        null,
                        null,
                        null,
                        null,
                        null,
                        new ObjectMapper()
                )
        );
    }

    public List<CourseCatalogDto> getCatalog() {
        return courseRepository.findAllCatalogCourses();
    }

    public List<Promotion> getActivePromotions() {
        return promotionRepository.findAllActiveOn(LocalDate.now());
    }

    public List<StudentSummaryDto> getStudents() {
        Map<Long, List<Long>> enrolledByStudent = enrollmentRepository.findAll().stream()
                .filter(e -> Enrollment.STATUS_ACTIVE.equals(e.getStatus())
                        || Enrollment.STATUS_COMPLETED.equals(e.getStatus()))
                .collect(Collectors.groupingBy(
                        Enrollment::getStudentId,
                        Collectors.mapping(Enrollment::getCourseId, Collectors.toList())
                ));

        return studentAccountRepository.findAllStudentRows().stream()
                .map(row -> new StudentSummaryDto(
                        row.getUserId(),
                        row.getName(),
                        row.getEmail(),
                        row.getMajor(),
                        row.getLevel(),
                        row.getRewardPoints(),
                        enrolledByStudent.getOrDefault(row.getUserId(), List.of())
                ))
                .toList();
    }

    public StudentSummaryDto getStudentSummary(Long studentId) {
        StudentRowProjection row = studentAccountRepository.findStudentRowById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student account not found."));
        List<Long> enrolled = enrollmentRepository.findByStudentId(studentId).stream()
                .filter(e -> Enrollment.STATUS_ACTIVE.equals(e.getStatus())
                        || Enrollment.STATUS_COMPLETED.equals(e.getStatus()))
                .map(Enrollment::getCourseId)
                .toList();
        return new StudentSummaryDto(
                row.getUserId(),
                row.getName(),
                row.getEmail(),
                row.getMajor(),
                row.getLevel(),
                row.getRewardPoints(),
                enrolled
        );
    }

    public List<PaymentHistoryDto> getPaymentHistory(Long studentId) {
        return paymentRepository.findPaymentHistory(studentId);
    }

    public GatewayStatusDto checkGatewayStatus(String provider) {
        return paymentGatewayService.checkGatewayStatus(provider);
    }

    public PaymentIntentResponse createPaymentIntent(PaymentIntentRequest request) {
        CartPreviewRequest previewReq = new CartPreviewRequest();
        previewReq.setStudentId(request.getStudentId());
        previewReq.setCourseIds(request.getCourseIds());
        previewReq.setCouponCode(request.getCouponCode());
        previewReq.setPointsToRedeem(request.getPointsToRedeem());

        CartPreviewResponse preview = previewCart(previewReq);
        if (!preview.valid()) {
            String err = preview.validationErrors().isEmpty()
                    ? "Cart validation failed."
                    : String.join(" ", preview.validationErrors());
            return new PaymentIntentResponse(false, null, null, "Gateway Validation", "VALIDATION_FAILED",
                    preview.finalTotal(), "BDT", null, 0L, err);
        }

        Map<Long, BigDecimal> coursePriceSnapshots = new LinkedHashMap<>();
        for (CartLineItemDto item : preview.items()) {
            coursePriceSnapshots.put(item.courseId(), item.originalPrice());
        }

        return paymentGatewayService.createPaymentIntent(
                preview.finalTotal(),
                request.getPaymentMethod(),
                preview.studentName(),
                preview.studentEmail(),
                request.getGatewayProvider(),
                coursePriceSnapshots
        );
    }

    public FunnelEvent recordFunnelEvent(Long userId, Long courseId, String eventType) {
        if (courseId == null || !courseRepository.existsById(courseId)) {
            throw new IllegalArgumentException("Course not found: " + courseId);
        }
        String normalized = eventType == null ? "" : eventType.trim().toUpperCase(Locale.ROOT);
        List<String> allowed = List.of("PAGE_VIEW", "SEARCH", "INQUIRY", "WEBINAR",
                "ADD_TO_CART", "CHECKOUT_START", "PURCHASE", "ABANDON");
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException("Unsupported funnel event type: " + eventType);
        }
        FunnelEvent event = new FunnelEvent();
        event.setUserId(userId);
        event.setCourseId(courseId);
        event.setEventType(normalized);
        FunnelEvent saved = funnelEventRepository.save(event);
        if (leadScoringService != null && userId != null) {
            try {
                leadScoringService.syncLeadAfterFunnelActivity(userId, null, null, normalized);
            } catch (Exception ignored) {
                // Lead sync must never block funnel event tracking
            }
        }
        return saved;
    }

    public CartPreviewResponse previewCart(CartPreviewRequest request) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Long studentId = request.getStudentId();
        StudentRowProjection studentRow = null;
        if (studentId == null) {
            errors.add("Please select a student account before checking out.");
        } else {
            studentRow = studentAccountRepository.findStudentRowById(studentId).orElse(null);
            if (studentRow == null) {
                errors.add("Student account #" + studentId + " was not found.");
            }
        }

        List<Long> requestedIds = request.getCourseIds() == null ? List.of() : request.getCourseIds();
        List<Long> uniqueIds = requestedIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (uniqueIds.size() < requestedIds.size()) {
            warnings.add("Duplicate course entries were removed from your cart.");
        }
        if (uniqueIds.isEmpty()) {
            errors.add("Your cart is empty. Add at least one course to proceed.");
        }

        Map<Long, Course> coursesById = courseRepository.findAllById(uniqueIds).stream()
                .collect(Collectors.toMap(Course::getCourseId, c -> c));

        List<Course> orderedCourses = new ArrayList<>();
        for (Long id : uniqueIds) {
            Course course = coursesById.get(id);
            if (course == null) {
                errors.add("Course #" + id + " does not exist.");
            } else if (!course.isPubliclyVisible()) {
                errors.add("Course '" + course.getTitle() + "' is not currently approved or active for enrollment.");
            } else {
                orderedCourses.add(course);
            }
        }

        Set<Long> enrolledCourseIds = studentId == null
                ? Set.of()
                : enrollmentRepository.findByStudentId(studentId).stream()
                .filter(e -> Enrollment.STATUS_ACTIVE.equals(e.getStatus())
                        || Enrollment.STATUS_COMPLETED.equals(e.getStatus()))
                .map(Enrollment::getCourseId)
                .collect(Collectors.toSet());

        DiscountEvaluation evaluation = discountService.evaluateCart(
                orderedCourses, enrolledCourseIds, request.getCouponCode());
        warnings.addAll(evaluation.warnings());

        for (CartLineItemDto line : evaluation.lines()) {
            if (line.alreadyEnrolled()) {
                errors.add("Student is already enrolled in '" + line.title() + "'. Remove it from the cart.");
            }
        }

        BigDecimal afterPromoTotal = evaluation.subtotal()
                .subtract(evaluation.promotionDiscount())
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        int availablePoints = studentRow != null && studentRow.getRewardPoints() != null
                ? studentRow.getRewardPoints()
                : 0;
        int requestedPoints = request.getPointsToRedeem() == null ? 0 : request.getPointsToRedeem();
        int redeemedPoints = 0;

        if (requestedPoints < 0) {
            errors.add("Reward points to redeem cannot be negative.");
        } else if (requestedPoints > availablePoints) {
            errors.add("Requested " + requestedPoints + " reward points, but only "
                    + availablePoints + " points are available.");
        } else if (requestedPoints > 0) {
            int maxRedeemable = afterPromoTotal.intValue();
            redeemedPoints = Math.min(requestedPoints, maxRedeemable);
            if (requestedPoints > maxRedeemable) {
                warnings.add("Reward points capped at " + maxRedeemable + " to match remaining balance.");
            }
        }

        BigDecimal pointsDiscount = BigDecimal.valueOf(redeemedPoints).setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalTotal = afterPromoTotal.subtract(pointsDiscount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return new CartPreviewResponse(
                studentRow != null ? studentRow.getUserId() : studentId,
                studentRow != null ? studentRow.getName() : null,
                studentRow != null ? studentRow.getEmail() : null,
                availablePoints,
                errors.isEmpty(),
                errors,
                warnings,
                evaluation.lines(),
                evaluation.subtotal(),
                evaluation.promotionDiscount(),
                redeemedPoints,
                pointsDiscount,
                finalTotal
        );
    }

    /**
     * Intentionally NOT @Transactional: external gateway HTTP calls execute outside any DB transaction.
     */
    public CheckoutResponse processCheckout(CheckoutRequest request) {
        String idempotencyKey = request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()
                ? request.getIdempotencyKey().trim()
                : "auto_" + UUID.randomUUID().toString().replace("-", "");

        // 1. Idempotency deduplication check
        if (paymentAttemptRepository != null && request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
            Optional<PaymentAttempt> existingOpt = paymentAttemptRepository.findByIdempotencyKey(idempotencyKey);
            if (existingOpt.isPresent()) {
                PaymentAttempt existing = existingOpt.get();
                if (request.getStudentId() != null && !existing.getStudentId().equals(request.getStudentId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Idempotency key belongs to another account.");
                }
                if (PaymentAttempt.STATUS_PAID.equals(existing.getStatus())) {
                    return settlementService.buildIdempotentPaidResponse(existing);
                }
                if (PaymentAttempt.STATUS_PENDING.equals(existing.getStatus())) {
                    CheckoutCartSnapshot snap = settlementService.deserializeSnapshot(existing.getCartSnapshotJson());
                    return new CheckoutResponse(
                            false,
                            PaymentAttempt.STATUS_PENDING,
                            existing.getTransactionRef(),
                            "Checkout attempt is already pending gateway verification.",
                            existing.getPaymentMethod(),
                            snap != null ? snap.subtotal() : existing.getExpectedAmount(),
                            snap != null ? snap.promotionDiscount() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            snap != null ? snap.pointsRedeemed() : 0,
                            snap != null ? snap.pointsDiscount() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            0,
                            List.of(),
                            List.of(),
                            existing.getGatewayProvider(),
                            existing.getIntentId(),
                            existing.getGatewayPageUrl()
                    );
                }
                // If previous attempt FAILED, allow retry with a derived retry key suffix so the student isn't stuck.
                String baseKey = idempotencyKey.length() > 105 ? idempotencyKey.substring(0, 105) : idempotencyKey;
                idempotencyKey = baseKey + "_retry_" + UUID.randomUUID().toString().substring(0, 6);
            }
        }

        // 2. Cart validation & live price calculation
        CartPreviewRequest previewReq = new CartPreviewRequest();
        previewReq.setStudentId(request.getStudentId());
        previewReq.setCourseIds(request.getCourseIds());
        previewReq.setCouponCode(request.getCouponCode());
        previewReq.setPointsToRedeem(request.getPointsToRedeem());

        CartPreviewResponse preview = previewCart(previewReq);
        if (!preview.valid()) {
            return new CheckoutResponse(
                    false,
                    "VALIDATION_FAILED",
                    null,
                    "Cart validation failed. Please review the errors below.",
                    null,
                    preview.subtotal(),
                    preview.promotionDiscount(),
                    preview.pointsRedeemed(),
                    preview.pointsDiscount(),
                    preview.finalTotal(),
                    preview.availableRewardPoints(),
                    preview.validationErrors(),
                    List.of(),
                    null,
                    null
            );
        }

        PaymentDetailsDto details = request.getPaymentDetails() != null ? request.getPaymentDetails() : new PaymentDetailsDto();

        // 3. Verify course prices haven't changed (e.g., concurrent Admin staged revision promotion) since intent creation
        Map<Long, BigDecimal> currentCoursePrices = new LinkedHashMap<>();
        for (CartLineItemDto item : preview.items()) {
            currentCoursePrices.put(item.courseId(), item.originalPrice());
        }
        if (!paymentGatewayService.verifyPriceSnapshot(details.getIntentId(), currentCoursePrices)) {
            return new CheckoutResponse(
                    false,
                    "PRICE_CHANGED",
                    null,
                    "Course pricing changed since payment intent was created. Please refresh your cart and try again.",
                    null,
                    preview.subtotal(),
                    preview.promotionDiscount(),
                    preview.pointsRedeemed(),
                    preview.pointsDiscount(),
                    preview.finalTotal(),
                    preview.availableRewardPoints(),
                    List.of("Course pricing changed after intent initialization. Please re-initialize checkout."),
                    List.of(),
                    details.getGatewayProvider(),
                    details.getIntentId()
            );
        }

        // 4. Build immutable cart snapshot & persist PENDING attempt before external gateway HTTP call
        CheckoutCartSnapshot snapshot = buildCartSnapshot(preview, request.getAffiliateClickId());
        boolean sslRequested = preview.finalTotal().compareTo(BigDecimal.ZERO) > 0
                && paymentGatewayService.isSslCommerzRequested(details.getGatewayProvider());

        String initialProvider = preview.finalTotal().compareTo(BigDecimal.ZERO) == 0
                ? "Zero-Balance Settlement"
                : (sslRequested ? "SSLCommerz Hosted Redirect"
                        : (details.getGatewayProvider() != null && !details.getGatewayProvider().isBlank()
                                ? details.getGatewayProvider() : "AUTO"));

        PaymentAttempt pendingAttempt = settlementService.createPendingAttempt(
                idempotencyKey,
                snapshot,
                initialProvider,
                details.getIntentId(),
                request.getPaymentMethod() != null ? request.getPaymentMethod() : "Card"
        );
        Long attemptId = pendingAttempt != null ? pendingAttempt.getAttemptId() : null;

        // 5. SSLCommerz two-step flow: NEVER mark PAID on session creation!
        if (sslRequested) {
            String tranId = "SSL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 14).toUpperCase(Locale.ROOT);
            String productNames = preview.items().stream()
                    .map(CartLineItemDto::title)
                    .collect(Collectors.joining(", "));

            // External HTTP call runs OUTSIDE any @Transactional boundary
            PaymentIntentResponse sslSession = paymentGatewayService.createSslCommerzRedirectSession(
                    preview.finalTotal(),
                    "BDT",
                    tranId,
                    preview.studentName(),
                    preview.studentEmail(),
                    productNames
            );

            if (!sslSession.success()) {
                settlementService.recordFailedAttempt(
                        attemptId, snapshot, request.getPaymentMethod() != null ? request.getPaymentMethod() : "Card",
                        sslSession.message(), tranId, false
                );
                return new CheckoutResponse(
                        false,
                        Payment.STATUS_FAILED,
                        tranId,
                        sslSession.message(),
                        "SSLCommerz Redirect",
                        preview.subtotal(),
                        preview.promotionDiscount(),
                        0,
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        preview.availableRewardPoints(),
                        List.of(sslSession.message()),
                        List.of(),
                        sslSession.provider(),
                        tranId
                );
            }

            settlementService.markAttemptPendingRedirect(
                    attemptId, tranId, sslSession.gatewayUrl(), sslSession.provider()
            );

            return new CheckoutResponse(
                    false,
                    PaymentAttempt.STATUS_PENDING,
                    tranId,
                    "SSLCommerz payment session initialized. Complete payment at the gateway; enrollment activates only after verified server-side IPN validation.",
                    "SSLCommerz Hosted Checkout",
                    preview.subtotal(),
                    preview.promotionDiscount(),
                    preview.pointsRedeemed(),
                    preview.pointsDiscount(),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    preview.availableRewardPoints(),
                    List.of(),
                    List.of(),
                    sslSession.provider(),
                    tranId,
                    sslSession.gatewayUrl()
            );
        }

        // 6. Standard Tokenized Sandbox / Stripe / Zero-Balance authorization (OUTSIDE @Transactional)
        GatewayResult gateway = paymentGatewayService.authorize(
                request.getPaymentMethod(),
                details,
                preview.finalTotal(),
                preview.studentName(),
                preview.studentEmail()
        );

        if (!gateway.inputValid()) {
            settlementService.markAttemptValidationFailed(attemptId, String.join("; ", gateway.validationErrors()));
            return new CheckoutResponse(
                    false,
                    "VALIDATION_FAILED",
                    null,
                    "Payment details validation failed.",
                    null,
                    preview.subtotal(),
                    preview.promotionDiscount(),
                    preview.pointsRedeemed(),
                    preview.pointsDiscount(),
                    preview.finalTotal(),
                    preview.availableRewardPoints(),
                    gateway.validationErrors(),
                    List.of(),
                    gateway.gatewayProvider(),
                    gateway.intentId()
            );
        }

        if (!gateway.approved()) {
            settlementService.recordFailedAttempt(
                    attemptId, snapshot, gateway.normalizedMethod(), gateway.message(), gateway.transactionRef(), true
            );
            return new CheckoutResponse(
                    false,
                    Payment.STATUS_FAILED,
                    gateway.transactionRef(),
                    gateway.message(),
                    gateway.maskedSource(),
                    preview.subtotal(),
                    preview.promotionDiscount(),
                    0,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    preview.availableRewardPoints(),
                    List.of(gateway.message()),
                    List.of(),
                    gateway.gatewayProvider(),
                    gateway.intentId()
            );
        }

        // 7. Verified approval -> commit atomic transactional settlement
        return settlementService.settleVerifiedPayment(
                attemptId,
                snapshot,
                gateway.normalizedMethod(),
                gateway.gatewayProvider(),
                gateway.transactionRef(),
                gateway.maskedSource(),
                gateway.intentId(),
                null
        );
    }

    /**
     * Handles SSLCommerz server-to-server IPN callbacks.
     * NEVER trusts the callback body alone: calls SSLCommerz Order Validation API outside any DB transaction,
     * and settles PENDING -> PAID ONLY when status, tran_id, currency, and exact amount match.
     */
    public CheckoutResponse handleSslCommerzIpn(String tranId, String valId, String reportedStatus) {
        if (paymentAttemptRepository == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment attempt ledger is unavailable.");
        }
        if (tranId == null || tranId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tran_id is required.");
        }

        PaymentAttempt attempt = paymentAttemptRepository.findByTransactionRef(tranId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Payment attempt not found for transaction reference: " + tranId));

        if (PaymentAttempt.STATUS_PAID.equals(attempt.getStatus())) {
            return settlementService.buildIdempotentPaidResponse(attempt);
        }

        CheckoutCartSnapshot snapshot = settlementService.deserializeSnapshot(attempt.getCartSnapshotJson());
        if (snapshot == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Corrupted cart snapshot on payment attempt #" + attempt.getAttemptId());
        }

        String normalizedReported = reportedStatus == null ? "" : reportedStatus.trim().toUpperCase(Locale.ROOT);
        if ("FAILED".equals(normalizedReported) || "CANCELLED".equals(normalizedReported)) {
            settlementService.recordFailedAttempt(
                    attempt.getAttemptId(), snapshot, attempt.getPaymentMethod(),
                    "SSLCommerz reported " + normalizedReported, attempt.getTransactionRef(), true
            );
            return new CheckoutResponse(
                    false,
                    normalizedReported,
                    attempt.getTransactionRef(),
                    "SSLCommerz payment was " + normalizedReported.toLowerCase(Locale.ROOT) + ".",
                    "SSLCommerz Hosted Checkout",
                    snapshot.subtotal(),
                    snapshot.promotionDiscount(),
                    0,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    0,
                    List.of("Payment " + normalizedReported.toLowerCase(Locale.ROOT) + " at gateway."),
                    List.of(),
                    attempt.getGatewayProvider(),
                    attempt.getIntentId()
            );
        }

        // Authoritative server-side Order Validation API call (OUTSIDE @Transactional)
        SslCommerzVerificationResult verification = paymentGatewayService.verifySslCommerzValidation(
                attempt.getTransactionRef(),
                valId,
                attempt.getExpectedAmount(),
                attempt.getCurrency()
        );

        if (!verification.verified()) {
            return new CheckoutResponse(
                    false,
                    "VERIFICATION_FAILED",
                    attempt.getTransactionRef(),
                    verification.message(),
                    "SSLCommerz Hosted Checkout",
                    snapshot.subtotal(),
                    snapshot.promotionDiscount(),
                    0,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    0,
                    List.of(verification.message()),
                    List.of(),
                    attempt.getGatewayProvider(),
                    attempt.getIntentId()
            );
        }

        String masked = verification.cardType() != null && !verification.cardType().isBlank()
                ? "SSLCommerz (" + verification.cardType() + ")"
                : "SSLCommerz Verified";

        return settlementService.settleVerifiedPayment(
                attempt.getAttemptId(),
                snapshot,
                attempt.getPaymentMethod(),
                attempt.getGatewayProvider(),
                attempt.getTransactionRef(),
                masked,
                attempt.getIntentId(),
                valId
        );
    }

    /**
     * Authenticated student return-URL verification endpoint: verifies attempt ownership,
     * then executes the exact same server-side SSLCommerz Order Validation API flow.
     */
    public CheckoutResponse verifySslCommerzPayment(Long studentId, String tranId, String valId) {
        if (paymentAttemptRepository == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment attempt ledger is unavailable.");
        }
        if (tranId == null || tranId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tranId is required.");
        }
        PaymentAttempt attempt = paymentAttemptRepository.findByTransactionRef(tranId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Payment attempt not found for transaction reference: " + tranId));
        if (!attempt.getStudentId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only verify your own payment attempts.");
        }
        return handleSslCommerzIpn(tranId, valId, null);
    }

    private CheckoutCartSnapshot buildCartSnapshot(CartPreviewResponse preview, Long affiliateClickId) {
        List<CartLineItemDto> items = preview.items();
        List<BigDecimal> pointsShareByLine = distributePointsDiscount(items, preview.pointsDiscount());
        List<SnapshotLine> snapshotLines = new ArrayList<>(items.size());

        int remainingPointsInt = preview.pointsRedeemed() != null ? preview.pointsRedeemed() : 0;
        for (int i = 0; i < items.size(); i++) {
            CartLineItemDto item = items.get(i);
            BigDecimal pointsDiscountShare = pointsShareByLine.get(i);
            int pointsRedeemedShare = (i == items.size() - 1)
                    ? Math.max(0, remainingPointsInt)
                    : Math.min(remainingPointsInt, pointsDiscountShare.intValue());
            remainingPointsInt -= pointsRedeemedShare;

            BigDecimal netAmount = item.finalPrice()
                    .subtract(pointsDiscountShare)
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);

            snapshotLines.add(new SnapshotLine(
                    item.courseId(),
                    item.title(),
                    item.originalPrice().setScale(2, RoundingMode.HALF_UP),
                    item.discountAmount().setScale(2, RoundingMode.HALF_UP),
                    pointsRedeemedShare,
                    pointsDiscountShare.setScale(2, RoundingMode.HALF_UP),
                    netAmount,
                    item.promotionId()
            ));
        }

        return new CheckoutCartSnapshot(
                preview.studentId(),
                preview.studentName(),
                preview.studentEmail(),
                preview.subtotal().setScale(2, RoundingMode.HALF_UP),
                preview.promotionDiscount().setScale(2, RoundingMode.HALF_UP),
                preview.pointsRedeemed() != null ? preview.pointsRedeemed() : 0,
                preview.pointsDiscount().setScale(2, RoundingMode.HALF_UP),
                preview.finalTotal().setScale(2, RoundingMode.HALF_UP),
                "BDT",
                affiliateClickId,
                snapshotLines,
                List.of()
        );
    }

    private List<BigDecimal> distributePointsDiscount(List<CartLineItemDto> items, BigDecimal pointsDiscount) {
        List<BigDecimal> shares = new ArrayList<>(items.size());
        if (pointsDiscount == null || pointsDiscount.compareTo(BigDecimal.ZERO) <= 0) {
            for (int i = 0; i < items.size(); i++) {
                shares.add(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }
            return shares;
        }

        BigDecimal afterPromoTotal = items.stream()
                .map(CartLineItemDto::finalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (afterPromoTotal.compareTo(BigDecimal.ZERO) <= 0) {
            for (int i = 0; i < items.size(); i++) {
                shares.add(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }
            return shares;
        }

        BigDecimal remaining = pointsDiscount.setScale(2, RoundingMode.HALF_UP);
        for (int i = 0; i < items.size(); i++) {
            BigDecimal lineAfterPromo = items.get(i).finalPrice();
            BigDecimal lineShare;
            if (i == items.size() - 1) {
                lineShare = remaining.min(lineAfterPromo);
            } else {
                lineShare = pointsDiscount
                        .multiply(lineAfterPromo)
                        .divide(afterPromoTotal, 2, RoundingMode.HALF_UP)
                        .min(lineAfterPromo)
                        .min(remaining);
                remaining = remaining.subtract(lineShare);
            }
            shares.add(lineShare.setScale(2, RoundingMode.HALF_UP));
        }
        return shares;
    }
}
