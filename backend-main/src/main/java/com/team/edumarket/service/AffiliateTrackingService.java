package com.team.edumarket.service;

import com.team.edumarket.dto.AffiliateDashboardResponse;
import com.team.edumarket.dto.AffiliateSummaryDto;
import com.team.edumarket.model.Affiliate;
import com.team.edumarket.model.AffiliateClick;
import com.team.edumarket.model.AffiliateCommission;
import com.team.edumarket.repository.AffiliateClickRepository;
import com.team.edumarket.repository.AffiliateCommissionRepository;
import com.team.edumarket.repository.AffiliateRepository;
import com.team.edumarket.repository.CourseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AffiliateTrackingService {

    // Tier-2 upline earns 25% of their own commission rate on downline affiliates' paid sales.
    private static final BigDecimal TIER2_MULTIPLIER = new BigDecimal("0.25");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final Set<String> VALID_STATUSES = Set.of(
            Affiliate.STATUS_PENDING,
            Affiliate.STATUS_APPROVED,
            Affiliate.STATUS_SUSPENDED
    );

    private final AffiliateRepository affiliateRepository;
    private final AffiliateClickRepository clickRepository;
    private final CourseRepository courseRepository;
    private final AffiliateCommissionRepository commissionRepository;

    @Autowired
    public AffiliateTrackingService(
            AffiliateRepository affiliateRepository,
            AffiliateClickRepository clickRepository,
            CourseRepository courseRepository,
            AffiliateCommissionRepository commissionRepository
    ) {
        this.affiliateRepository = affiliateRepository;
        this.clickRepository = clickRepository;
        this.courseRepository = courseRepository;
        this.commissionRepository = commissionRepository;
    }

    public AffiliateTrackingService(
            AffiliateRepository affiliateRepository,
            AffiliateClickRepository clickRepository,
            CourseRepository courseRepository
    ) {
        this(affiliateRepository, clickRepository, courseRepository, null);
    }

    public List<AffiliateSummaryDto> listAllAffiliates() {
        return affiliateRepository.findAllByOrderByUserIdAsc()
                .stream()
                .map(this::buildSummary)
                .toList();
    }

    public AffiliateDashboardResponse getDashboard(Long affiliateId) {
        Affiliate affiliate = affiliateRepository.findById(affiliateId)
                .orElseThrow(() -> new IllegalArgumentException("Affiliate not found"));

        AffiliateSummaryDto summary = buildSummary(affiliate);
        BigDecimal tier2OverrideRate = affiliate.getCommissionRate()
                .multiply(TIER2_MULTIPLIER)
                .setScale(2, RoundingMode.HALF_UP);

        List<AffiliateSummaryDto> downlines = affiliateRepository.findByParentAffiliateId(affiliateId)
                .stream()
                .filter(child -> !isCycleOrSelf(affiliate, child))
                .map(this::buildSummary)
                .toList();

        List<AffiliateClick> recentClicks = clickRepository.findByAffiliateIdOrderByClickedAtDesc(affiliateId);

        return new AffiliateDashboardResponse(summary, tier2OverrideRate, downlines, recentClicks);
    }

    @Transactional
    public AffiliateClick trackClick(String referralCode, Long courseId, String source) {
        if (referralCode == null || referralCode.isBlank()) {
            throw new IllegalArgumentException("Referral code is required");
        }
        if (!courseRepository.existsById(courseId)) {
            throw new IllegalArgumentException("Course not found");
        }

        Affiliate affiliate = affiliateRepository.findByReferralCodeIgnoreCase(referralCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Affiliate referral code not found"));

        if (!Affiliate.STATUS_APPROVED.equals(affiliate.getStatus())) {
            throw new IllegalArgumentException("Affiliate account is " + affiliate.getStatus() + " and cannot track clicks");
        }

        AffiliateClick click = new AffiliateClick();
        click.setAffiliateId(affiliate.getUserId());
        click.setCourseId(courseId);
        click.setSource(source != null && !source.isBlank() ? source.trim().toLowerCase() : "direct");
        return clickRepository.save(click);
    }

    @Transactional
    public AffiliateClick attributeEnrollment(Long clickId, Long enrollmentId) {
        AffiliateClick click = clickRepository.findById(clickId)
                .orElseThrow(() -> new IllegalArgumentException("Click record not found"));

        if (!clickRepository.enrollmentExists(enrollmentId)) {
            throw new IllegalArgumentException("Enrollment not found");
        }

        if (click.getEnrollmentId() != null) {
            throw new IllegalArgumentException("This click is already linked to an enrollment");
        }
        if (clickRepository.existsByEnrollmentId(enrollmentId)) {
            throw new IllegalArgumentException("This enrollment is already attributed to another click");
        }

        click.setEnrollmentId(enrollmentId);
        return clickRepository.save(click);
    }

    /**
     * Automatically attributes a verified checkout enrollment to a valid affiliate click and
     * snapshots immutable Tier-1 and Tier-2 commissions into {@code affiliate_commissions}.
     *
     * Guards against:
     *  - Unapproved or suspended affiliates
     *  - Click/course mismatch or already-attributed clicks/enrollments
     *  - Self-referrals (affiliate == purchasing student)
     *  - Self-parenting (A -> A) and 2-node parent cycles (A -> B -> A)
     *  - Duplicate commission rows for (affiliate_id, payment_id, tier)
     */
    @Transactional
    public List<AffiliateCommission> attributeAndSnapshotCommissions(
            Long studentId,
            Long courseId,
            Long enrollmentId,
            Long paymentId,
            BigDecimal paidAmount,
            Long affiliateClickId
    ) {
        if (affiliateClickId == null || studentId == null || courseId == null || enrollmentId == null || paymentId == null) {
            return List.of();
        }
        AffiliateClick click = clickRepository.findById(affiliateClickId).orElse(null);
        if (click == null || !courseId.equals(click.getCourseId())) {
            return List.of();
        }
        if (click.getEnrollmentId() != null || clickRepository.existsByEnrollmentId(enrollmentId)) {
            return List.of();
        }

        Affiliate affiliate = affiliateRepository.findById(click.getAffiliateId()).orElse(null);
        if (affiliate == null || !Affiliate.STATUS_APPROVED.equals(affiliate.getStatus())) {
            return List.of();
        }
        // Block self-referral fraud
        if (affiliate.getUserId().equals(studentId)) {
            return List.of();
        }

        click.setEnrollmentId(enrollmentId);
        clickRepository.save(click);

        if (commissionRepository == null || paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }

        BigDecimal gross = paidAmount.setScale(2, RoundingMode.HALF_UP);
        List<AffiliateCommission> created = new ArrayList<>();

        // Tier-1 direct commission snapshot
        if (!commissionRepository.existsByAffiliateIdAndPaymentIdAndTier(affiliate.getUserId(), paymentId, (short) 1)) {
            BigDecimal tier1Rate = nonNull(affiliate.getCommissionRate()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal tier1Amount = gross.multiply(tier1Rate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);

            AffiliateCommission tier1 = new AffiliateCommission();
            tier1.setAffiliateId(affiliate.getUserId());
            tier1.setPaymentId(paymentId);
            tier1.setEnrollmentId(enrollmentId);
            tier1.setTier((short) 1);
            tier1.setCommissionRate(tier1Rate);
            tier1.setGrossAmount(gross);
            tier1.setCommissionAmount(tier1Amount);
            tier1.setStatus(AffiliateCommission.STATUS_EARNED);
            created.add(commissionRepository.save(tier1));
        }

        // Tier-2 upline commission snapshot (with self-parent and 2-node cycle protection)
        Long parentId = affiliate.getParentAffiliateId();
        if (parentId != null && !parentId.equals(affiliate.getUserId()) && !parentId.equals(studentId)) {
            Affiliate parent = affiliateRepository.findById(parentId).orElse(null);
            if (parent != null
                    && Affiliate.STATUS_APPROVED.equals(parent.getStatus())
                    && !isCycleOrSelf(parent, affiliate)
                    && !commissionRepository.existsByAffiliateIdAndPaymentIdAndTier(parent.getUserId(), paymentId, (short) 2)) {
                BigDecimal tier2Rate = nonNull(parent.getCommissionRate())
                        .multiply(TIER2_MULTIPLIER)
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal tier2Amount = gross.multiply(tier2Rate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);

                AffiliateCommission tier2 = new AffiliateCommission();
                tier2.setAffiliateId(parent.getUserId());
                tier2.setPaymentId(paymentId);
                tier2.setEnrollmentId(enrollmentId);
                tier2.setTier((short) 2);
                tier2.setCommissionRate(tier2Rate);
                tier2.setGrossAmount(gross);
                tier2.setCommissionAmount(tier2Amount);
                tier2.setStatus(AffiliateCommission.STATUS_EARNED);
                created.add(commissionRepository.save(tier2));
            }
        }

        return created;
    }

    @Transactional
    public AffiliateSummaryDto updateStatus(Long affiliateId, String newStatus) {
        if (newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException("Status is required");
        }
        String normalized = newStatus.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException("Invalid status: " + newStatus);
        }

        Affiliate affiliate = affiliateRepository.findById(affiliateId)
                .orElseThrow(() -> new IllegalArgumentException("Affiliate not found"));

        affiliate.setStatus(normalized);
        Affiliate saved = affiliateRepository.save(affiliate);
        return buildSummary(saved);
    }

    private boolean isCycleOrSelf(Affiliate parent, Affiliate child) {
        if (parent == null || child == null || parent.getUserId() == null || child.getUserId() == null) {
            return true;
        }
        if (parent.getUserId().equals(child.getUserId())) {
            return true;
        }
        // Detect 2-node parent cycle: A -> B -> A
        return parent.getParentAffiliateId() != null && parent.getParentAffiliateId().equals(child.getUserId());
    }

    private AffiliateSummaryDto buildSummary(Affiliate affiliate) {
        Long id = affiliate.getUserId();
        String name = affiliateRepository.findUserNameById(id).orElse("Affiliate #" + id);

        long totalClicks = clickRepository.countByAffiliateId(id);
        long paidConversions = clickRepository.countPaidConversionsForAffiliate(id);
        BigDecimal directRevenue = nonNull(clickRepository.sumPaidRevenueForAffiliate(id))
                .setScale(2, RoundingMode.HALF_UP);

        boolean approved = Affiliate.STATUS_APPROVED.equals(affiliate.getStatus());

        BigDecimal tier1Commission = approved
                ? directRevenue.multiply(affiliate.getCommissionRate())
                        .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        List<Affiliate> downlines = affiliateRepository.findByParentAffiliateId(id).stream()
                .filter(child -> !isCycleOrSelf(affiliate, child))
                .toList();
        BigDecimal tier2Rate = affiliate.getCommissionRate().multiply(TIER2_MULTIPLIER);

        BigDecimal tier2Commission = BigDecimal.ZERO;
        if (approved) {
            for (Affiliate child : downlines) {
                if (Affiliate.STATUS_APPROVED.equals(child.getStatus())) {
                    BigDecimal childRevenue = nonNull(clickRepository.sumPaidRevenueForAffiliate(child.getUserId()));
                    tier2Commission = tier2Commission.add(
                            childRevenue.multiply(tier2Rate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP)
                    );
                }
            }
        }
        tier2Commission = tier2Commission.setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalCommission = tier1Commission.add(tier2Commission).setScale(2, RoundingMode.HALF_UP);

        return new AffiliateSummaryDto(
                id,
                name,
                affiliate.getReferralCode(),
                affiliate.getCommissionRate(),
                affiliate.getStatus(),
                affiliate.getParentAffiliateId(),
                totalClicks,
                paidConversions,
                directRevenue,
                tier1Commission,
                tier2Commission,
                totalCommission,
                downlines.size()
        );
    }

    private BigDecimal nonNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
