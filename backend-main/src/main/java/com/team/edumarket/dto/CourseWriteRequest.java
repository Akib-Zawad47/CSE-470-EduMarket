package com.team.edumarket.dto;

import java.math.BigDecimal;

public record CourseWriteRequest(
        String title,
        String description,
        String level,
        BigDecimal price,
        Boolean submitForReview,
        String changeSummary
) {}
