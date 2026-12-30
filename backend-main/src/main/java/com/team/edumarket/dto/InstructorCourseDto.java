package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record InstructorCourseDto(
        Long courseId,
        Long instructorId,
        String title,
        String description,
        String level,
        BigDecimal price,
        String approvalStatus,
        boolean isActive,
        LocalDateTime submittedAt,
        LocalDateTime publishedAt,
        LocalDateTime approvedAt,
        String rejectionReason,
        String pendingRevisionStatus,
        long enrollmentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        CourseRevisionDto pendingRevision,
        CourseRevisionDto latestRevision
) {}
