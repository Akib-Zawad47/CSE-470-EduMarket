package com.edumarket.core.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface PaymentHistoryDto {
    Long getPaymentId();
    Long getEnrollmentId();
    Long getStudentId();
    String getStudentName();
    Long getCourseId();
    String getCourseTitle();
    BigDecimal getAmount();
    String getPaymentMethod();
    String getPaymentStatus();
    LocalDateTime getTransactionDate();
    Long getInvoiceId();
    String getInvoiceNumber();
}
