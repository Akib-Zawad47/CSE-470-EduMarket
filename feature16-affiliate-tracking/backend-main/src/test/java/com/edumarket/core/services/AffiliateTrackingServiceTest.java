package com.edumarket.core.services;

import com.edumarket.core.dto.AffiliateDashboardResponse;
import com.edumarket.core.models.Affiliate;
import com.edumarket.core.repositories.AffiliateClickRepository;
import com.edumarket.core.repositories.AffiliateRepository;
import com.edumarket.core.repositories.CourseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AffiliateTrackingServiceTest {

    @Mock
    private AffiliateRepository affiliateRepository;

    @Mock
    private AffiliateClickRepository clickRepository;

    @Mock
    private CourseRepository courseRepository;

    @InjectMocks
    private AffiliateTrackingService affiliateTrackingService;

    @Test
    void dashboardCalculatesTier1AndTier2Commissions() {
        Affiliate parent = new Affiliate();
        parent.setUserId(9L);
        parent.setReferralCode("KABIR10");
        parent.setCommissionRate(new BigDecimal("10.00"));
        parent.setStatus(Affiliate.STATUS_APPROVED);

        Affiliate child = new Affiliate();
        child.setUserId(10L);
        child.setReferralCode("LIMA05");
        child.setCommissionRate(new BigDecimal("5.00"));
        child.setStatus(Affiliate.STATUS_APPROVED);
        child.setParentAffiliateId(9L);

        when(affiliateRepository.findById(9L)).thenReturn(Optional.of(parent));
        when(affiliateRepository.findUserNameById(9L)).thenReturn(Optional.of("Kabir"));
        when(affiliateRepository.findUserNameById(10L)).thenReturn(Optional.of("Lima"));
        when(affiliateRepository.findByParentAffiliateId(9L)).thenReturn(List.of(child));
        when(affiliateRepository.findByParentAffiliateId(10L)).thenReturn(List.of());

        when(clickRepository.sumPaidRevenueForAffiliate(9L)).thenReturn(new BigDecimal("4500.00"));
        when(clickRepository.sumPaidRevenueForAffiliate(10L)).thenReturn(new BigDecimal("4000.00"));
        when(clickRepository.countByAffiliateId(9L)).thenReturn(2L);
        when(clickRepository.countPaidConversionsForAffiliate(9L)).thenReturn(1L);
        when(clickRepository.findByAffiliateIdOrderByClickedAtDesc(9L)).thenReturn(List.of());

        AffiliateDashboardResponse dashboard = affiliateTrackingService.getDashboard(9L);

        // Tier 1: 10% of 4500 = 450.00
        assertEquals(new BigDecimal("450.00"), dashboard.getSummary().getTier1Commission());
        // Tier 2: (10% * 0.25 = 2.50%) of 4000 = 100.00
        assertEquals(new BigDecimal("100.00"), dashboard.getSummary().getTier2Commission());
        assertEquals(new BigDecimal("550.00"), dashboard.getSummary().getTotalCommission());
    }

    @Test
    void trackClickRejectsUnapprovedAffiliate() {
        Affiliate pending = new Affiliate();
        pending.setUserId(11L);
        pending.setReferralCode("NEW10");
        pending.setStatus(Affiliate.STATUS_PENDING);

        when(courseRepository.existsById(1L)).thenReturn(true);
        when(affiliateRepository.findByReferralCodeIgnoreCase("NEW10")).thenReturn(Optional.of(pending));

        assertThrows(IllegalArgumentException.class,
                () -> affiliateTrackingService.trackClick("NEW10", 1L, "facebook"));
    }
}
