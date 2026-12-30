package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminCourseDto(
        Long courseId,
        Long instructorId,
        String instructorName,
        String instructorEmail,
        String title,
        String description,
        String level,
        BigDecimal price,
        String approvalStatus,
        Long approvedBy,
        String approvedByName,
        LocalDateTime approvedAt,
        String rejectionReason,
        long enrollmentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean isActive,
        LocalDateTime submittedAt,
        LocalDateTime publishedAt,
        String pendingRevisionStatus,
        CourseRevisionDto pendingRevision
) {}
