package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import com.team.edumarket.service.CheckoutDiscountService.DiscountEvaluation;
import com.team.edumarket.service.PaymentGatewayService.GatewayResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CheckoutService {

    private final CourseRepository courseRepository;
    private final PromotionRepository promotionRepository;
    private final StudentAccountRepository StudentAccountRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final FunnelEventRepository funnelEventRepository;
    private final CheckoutDiscountService discountService;
    private final PaymentGatewayService paymentGatewayService;
    private final InvoiceService invoiceService;

    public CheckoutService(
            CourseRepository courseRepository,
            PromotionRepository promotionRepository,
            StudentAccountRepository StudentAccountRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            FunnelEventRepository funnelEventRepository,
            CheckoutDiscountService discountService,
            PaymentGatewayService paymentGatewayService,
            InvoiceService invoiceService
    ) {
        this.courseRepository = courseRepository;
        this.promotionRepository = promotionRepository;
        this.StudentAccountRepository = StudentAccountRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.funnelEventRepository = funnelEventRepository;
        this.discountService = discountService;
        this.paymentGatewayService = paymentGatewayService;
        this.invoiceService = invoiceService;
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

        return StudentAccountRepository.findAllStudentRows().stream()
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

    public List<PaymentHistoryDto> getPaymentHistory(Long studentId) {
        return paymentRepository.findPaymentHistory(studentId);
    }

    public GatewayStatusDto checkGatewayStatus(String provider, String stripeKey, String sslStoreId) {
        return paymentGatewayService.checkGatewayStatus(provider, stripeKey, sslStoreId);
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
                    preview.finalTotal(), "USD", null, 0L, err);
        }

        return paymentGatewayService.createPaymentIntent(
                preview.finalTotal(),
                request.getPaymentMethod(),
                preview.studentName(),
                preview.studentEmail(),
                request.getGatewayProvider(),
                request.getStripeSecretKey(),
                request.getSslStoreId(),
                request.getSslStorePasswd()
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
        return funnelEventRepository.save(event);
    }

    public CartPreviewResponse previewCart(CartPreviewRequest request) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Long studentId = request.getStudentId();
        StudentRowProjection studentRow = null;
        if (studentId == null) {
            errors.add("Please select a student account before checking out.");
        } else {
            studentRow = StudentAccountRepository.findStudentRowById(studentId).orElse(null);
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

    @Transactional
    public CheckoutResponse processCheckout(CheckoutRequest request) {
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

        GatewayResult gateway = paymentGatewayService.authorize(
                request.getPaymentMethod(),
                request.getPaymentDetails(),
                preview.finalTotal(),
                preview.studentName(),
                preview.studentEmail()
        );

        if (!gateway.inputValid()) {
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

        List<BigDecimal> netLineAmounts = distributeNetAmounts(preview.items(), preview.pointsDiscount());

        if (!gateway.approved()) {
            persistFailedAttempt(preview, netLineAmounts, gateway.normalizedMethod());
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

        StudentAccount student = StudentAccountRepository.findById(preview.studentId())
                .orElseThrow(() -> new IllegalStateException("Student account not found."));
        int updatedPoints = Math.max(0, student.getRewardPoints() - preview.pointsRedeemed());
        student.setRewardPoints(updatedPoints);
        StudentAccountRepository.save(student);

        long nextSeq = Optional.ofNullable(invoiceRepository.findMaxInvoiceId()).orElse(0L) + 1L;
        int year = LocalDate.now().getYear();
        List<Long> createdInvoiceIds = new ArrayList<>();

        for (int i = 0; i < preview.items().size(); i++) {
            CartLineItemDto item = preview.items().get(i);
            BigDecimal netAmount = netLineAmounts.get(i);

            Enrollment enrollment = upsertEnrollment(
                    preview.studentId(), item.courseId(), Enrollment.STATUS_ACTIVE);

            Payment payment = new Payment();
            payment.setEnrollmentId(enrollment.getEnrollmentId());
            payment.setPromotionId(item.promotionId());
            payment.setAmount(netAmount);
            payment.setPaymentMethod(gateway.normalizedMethod());
            payment.setPaymentStatus(Payment.STATUS_PAID);
            payment.setTransactionDate(LocalDateTime.now());
            payment = paymentRepository.save(payment);

            Invoice invoice = new Invoice();
            invoice.setPaymentId(payment.getPaymentId());
            invoice.setInvoiceNumber(formatUniqueInvoiceNumber(year, nextSeq++));
            invoice.setTotalAmount(netAmount);
            invoice.setIssueDate(LocalDate.now());
            invoice = invoiceRepository.save(invoice);
            createdInvoiceIds.add(invoice.getInvoiceId());

            saveFunnelEvent(preview.studentId(), item.courseId(), "PURCHASE");
        }

        List<InvoiceSummaryDto> invoiceDtos = createdInvoiceIds.stream()
                .map(invoiceService::getInvoice)
                .toList();

        return new CheckoutResponse(
                true,
                Payment.STATUS_PAID,
                gateway.transactionRef(),
                "Payment successful! Enrollments activated and PDF invoices generated.",
                gateway.maskedSource(),
                preview.subtotal(),
                preview.promotionDiscount(),
                preview.pointsRedeemed(),
                preview.pointsDiscount(),
                preview.finalTotal(),
                updatedPoints,
                List.of(),
                invoiceDtos,
                gateway.gatewayProvider(),
                gateway.intentId()
        );
    }

    private void persistFailedAttempt(
            CartPreviewResponse preview,
            List<BigDecimal> netLineAmounts,
            String method
    ) {
        for (int i = 0; i < preview.items().size(); i++) {
            CartLineItemDto item = preview.items().get(i);
            Enrollment enrollment = upsertEnrollment(
                    preview.studentId(), item.courseId(), Enrollment.STATUS_PENDING);

            Payment failed = new Payment();
            failed.setEnrollmentId(enrollment.getEnrollmentId());
            failed.setPromotionId(item.promotionId());
            failed.setAmount(netLineAmounts.get(i));
            failed.setPaymentMethod(method);
            failed.setPaymentStatus(Payment.STATUS_FAILED);
            failed.setTransactionDate(LocalDateTime.now());
            paymentRepository.save(failed);

            saveFunnelEvent(preview.studentId(), item.courseId(), "ABANDON");
        }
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

    private List<BigDecimal> distributeNetAmounts(List<CartLineItemDto> items, BigDecimal pointsDiscount) {
        List<BigDecimal> result = new ArrayList<>(items.size());
        if (pointsDiscount.compareTo(BigDecimal.ZERO) <= 0) {
            for (CartLineItemDto item : items) {
                result.add(item.finalPrice().setScale(2, RoundingMode.HALF_UP));
            }
            return result;
        }

        BigDecimal afterPromoTotal = items.stream()
                .map(CartLineItemDto::finalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (afterPromoTotal.compareTo(BigDecimal.ZERO) <= 0) {
            for (int i = 0; i < items.size(); i++) {
                result.add(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }
            return result;
        }

        BigDecimal remainingPoints = pointsDiscount;
        for (int i = 0; i < items.size(); i++) {
            BigDecimal lineAfterPromo = items.get(i).finalPrice();
            BigDecimal linePointsShare;
            if (i == items.size() - 1) {
                linePointsShare = remainingPoints.min(lineAfterPromo);
            } else {
                linePointsShare = pointsDiscount
                        .multiply(lineAfterPromo)
                        .divide(afterPromoTotal, 2, RoundingMode.HALF_UP)
                        .min(lineAfterPromo)
                        .min(remainingPoints);
                remainingPoints = remainingPoints.subtract(linePointsShare);
            }
            result.add(lineAfterPromo.subtract(linePointsShare).setScale(2, RoundingMode.HALF_UP));
        }
        return result;
    }

    private String formatUniqueInvoiceNumber(int year, long seq) {
        String candidate = String.format("INV-%d-%04d", year, seq);
        if (!invoiceRepository.existsByInvoiceNumber(candidate)) {
            return candidate;
        }
        return "INV-" + year + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
