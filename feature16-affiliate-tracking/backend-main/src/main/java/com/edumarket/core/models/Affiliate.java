package com.edumarket.core.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "affiliates")
public class Affiliate {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_SUSPENDED = "SUSPENDED";

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "role", nullable = false, length = 15)
    private String role = "AFFILIATE";

    @Column(name = "referral_code", nullable = false, unique = true, length = 40)
    private String referralCode;

    @Column(name = "commission_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionRate;

    @Column(name = "status", nullable = false, length = 15)
    private String status = STATUS_PENDING;

    @Column(name = "parent_affiliate_id")
    private Long parentAffiliateId;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getReferralCode() { return referralCode; }
    public void setReferralCode(String referralCode) { this.referralCode = referralCode; }
    public BigDecimal getCommissionRate() { return commissionRate; }
    public void setCommissionRate(BigDecimal commissionRate) { this.commissionRate = commissionRate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getParentAffiliateId() { return parentAffiliateId; }
    public void setParentAffiliateId(Long parentAffiliateId) { this.parentAffiliateId = parentAffiliateId; }
}
