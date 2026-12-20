package com.team.edumarket.dto;

import java.math.BigDecimal;

public class AffiliateSummaryDto {

    private final Long userId;
    private final String name;
    private final String referralCode;
    private final BigDecimal commissionRate;
    private final String status;
    private final Long parentAffiliateId;
    private final long totalClicks;
    private final long paidConversions;
    private final BigDecimal directRevenue;
    private final BigDecimal tier1Commission;
    private final BigDecimal tier2Commission;
    private final BigDecimal totalCommission;
    private final int downlineCount;

    public AffiliateSummaryDto(Long userId, String name, String referralCode, BigDecimal commissionRate,
                               String status, Long parentAffiliateId, long totalClicks, long paidConversions,
                               BigDecimal directRevenue, BigDecimal tier1Commission, BigDecimal tier2Commission,
                               BigDecimal totalCommission, int downlineCount) {
        this.userId = userId;
        this.name = name;
        this.referralCode = referralCode;
        this.commissionRate = commissionRate;
        this.status = status;
        this.parentAffiliateId = parentAffiliateId;
        this.totalClicks = totalClicks;
        this.paidConversions = paidConversions;
        this.directRevenue = directRevenue;
        this.tier1Commission = tier1Commission;
        this.tier2Commission = tier2Commission;
        this.totalCommission = totalCommission;
        this.downlineCount = downlineCount;
    }

    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public String getReferralCode() { return referralCode; }
    public BigDecimal getCommissionRate() { return commissionRate; }
    public String getStatus() { return status; }
    public Long getParentAffiliateId() { return parentAffiliateId; }
    public long getTotalClicks() { return totalClicks; }
    public long getPaidConversions() { return paidConversions; }
    public BigDecimal getDirectRevenue() { return directRevenue; }
    public BigDecimal getTier1Commission() { return tier1Commission; }
    public BigDecimal getTier2Commission() { return tier2Commission; }
    public BigDecimal getTotalCommission() { return totalCommission; }
    public int getDownlineCount() { return downlineCount; }
}
