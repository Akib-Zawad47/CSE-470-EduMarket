package com.edumarket.core.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record InvoiceSummaryDto(
        Long invoiceId,
        String invoiceNumber,
        Long paymentId,
        Long enrollmentId,
        Long studentId,
        String studentName,
        String studentEmail,
        String studentMajor,
        String studentLevel,
        Long courseId,
        String courseTitle,
        BigDecimal originalPrice,
        BigDecimal discountAmount,
        String couponCode,
        String promotionType,
        String paymentMethod,
        String paymentStatus,
        BigDecimal totalAmount,
        LocalDate issueDate,
        LocalDateTime transactionDate
) {}
