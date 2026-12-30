package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminEnrollmentDto(
        Long enrollmentId,
        Long studentId,
        String studentName,
        String studentEmail,
        Long courseId,
        String courseTitle,
        BigDecimal coursePrice,
        String status,
        LocalDate enrolledDate
) {}
