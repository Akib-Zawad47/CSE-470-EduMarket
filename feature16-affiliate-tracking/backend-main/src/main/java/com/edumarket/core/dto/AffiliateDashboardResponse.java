package com.edumarket.core.dto;

import com.edumarket.core.models.AffiliateClick;

import java.math.BigDecimal;
import java.util.List;

public class AffiliateDashboardResponse {

    private final AffiliateSummaryDto summary;
    private final BigDecimal tier2OverrideRatePercent;
    private final List<AffiliateSummaryDto> downlineAffiliates;
    private final List<AffiliateClick> recentClicks;

    public AffiliateDashboardResponse(AffiliateSummaryDto summary,
                                      BigDecimal tier2OverrideRatePercent,
                                      List<AffiliateSummaryDto> downlineAffiliates,
                                      List<AffiliateClick> recentClicks) {
        this.summary = summary;
        this.tier2OverrideRatePercent = tier2OverrideRatePercent;
        this.downlineAffiliates = downlineAffiliates;
        this.recentClicks = recentClicks;
    }

    public AffiliateSummaryDto getSummary() { return summary; }
    public BigDecimal getTier2OverrideRatePercent() { return tier2OverrideRatePercent; }
    public List<AffiliateSummaryDto> getDownlineAffiliates() { return downlineAffiliates; }
    public List<AffiliateClick> getRecentClicks() { return recentClicks; }
}
