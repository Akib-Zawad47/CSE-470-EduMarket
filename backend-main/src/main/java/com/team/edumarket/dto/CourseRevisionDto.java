package com.team.edumarket.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CourseRevisionDto(
        Long revisionId,
        Long courseId,
        Long instructorId,
        String instructorName,
        String currentTitle,
        String currentDescription,
        String currentLevel,
        BigDecimal currentPrice,
        String proposedTitle,
        String proposedDescription,
        String proposedLevel,
        BigDecimal proposedPrice,
        String changeSummary,
        String status,
        LocalDateTime submittedAt,
        Long reviewedBy,
        String reviewedByName,
        LocalDateTime reviewedAt,
        String reviewNotes
) {}
