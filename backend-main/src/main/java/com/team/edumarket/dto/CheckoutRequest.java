package com.team.edumarket.dto;

import java.util.List;

public class CheckoutRequest {
    private Long studentId;
    private List<Long> courseIds;
    private String couponCode;
    private Integer pointsToRedeem;
    private String paymentMethod;
    private PaymentDetailsDto paymentDetails;
    private String idempotencyKey;
    private Long affiliateClickId;

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public List<Long> getCourseIds() { return courseIds; }
    public void setCourseIds(List<Long> courseIds) { this.courseIds = courseIds; }
    public String getCouponCode() { return couponCode; }
    public void setCouponCode(String couponCode) { this.couponCode = couponCode; }
    public Integer getPointsToRedeem() { return pointsToRedeem; }
    public void setPointsToRedeem(Integer pointsToRedeem) { this.pointsToRedeem = pointsToRedeem; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public PaymentDetailsDto getPaymentDetails() { return paymentDetails; }
    public void setPaymentDetails(PaymentDetailsDto paymentDetails) { this.paymentDetails = paymentDetails; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Long getAffiliateClickId() { return affiliateClickId; }
    public void setAffiliateClickId(Long affiliateClickId) { this.affiliateClickId = affiliateClickId; }
}
