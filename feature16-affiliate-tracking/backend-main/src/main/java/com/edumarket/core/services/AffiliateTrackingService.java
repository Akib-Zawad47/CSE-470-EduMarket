package com.edumarket.core.services;

import com.edumarket.core.dto.AffiliateDashboardResponse;
import com.edumarket.core.dto.AffiliateSummaryDto;
import com.edumarket.core.models.Affiliate;
import com.edumarket.core.models.AffiliateClick;
import com.edumarket.core.repositories.AffiliateClickRepository;
import com.edumarket.core.repositories.AffiliateRepository;
import com.edumarket.core.repositories.CourseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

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

    public AffiliateTrackingService(AffiliateRepository affiliateRepository,
                                    AffiliateClickRepository clickRepository,
                                    CourseRepository courseRepository) {
        this.affiliateRepository = affiliateRepository;
        this.clickRepository = clickRepository;
        this.courseRepository = courseRepository;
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

        List<Affiliate> downlines = affiliateRepository.findByParentAffiliateId(id);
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
