package com.edumarket.core.dto;

import java.util.List;

public class PaymentIntentRequest {
    private Long studentId;
    private List<Long> courseIds;
    private String couponCode;
    private Integer pointsToRedeem;
    private String paymentMethod;
    private String gatewayProvider;
    private String stripeSecretKey;
    private String sslStoreId;
    private String sslStorePasswd;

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
    public String getGatewayProvider() { return gatewayProvider; }
    public void setGatewayProvider(String gatewayProvider) { this.gatewayProvider = gatewayProvider; }
    public String getStripeSecretKey() { return stripeSecretKey; }
    public void setStripeSecretKey(String stripeSecretKey) { this.stripeSecretKey = stripeSecretKey; }
    public String getSslStoreId() { return sslStoreId; }
    public void setSslStoreId(String sslStoreId) { this.sslStoreId = sslStoreId; }
    public String getSslStorePasswd() { return sslStorePasswd; }
    public void setSslStorePasswd(String sslStorePasswd) { this.sslStorePasswd = sslStorePasswd; }
}
