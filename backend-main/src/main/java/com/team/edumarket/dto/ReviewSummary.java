package com.team.edumarket.dto;

import java.time.LocalDate;

public record ReviewSummary(
        String studentName,
        int rating,
        String comment,
        LocalDate reviewDate,
        String courseTitle) {
}
