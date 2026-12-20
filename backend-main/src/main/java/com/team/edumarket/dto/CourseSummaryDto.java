package com.team.edumarket.dto;

import java.math.BigDecimal;

public class CourseSummaryDto {

    private final Long courseId;
    private final String title;
    private final BigDecimal price;

    public CourseSummaryDto(Long courseId, String title, BigDecimal price) {
        this.courseId = courseId;
        this.title = title;
        this.price = price;
    }

    public Long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public BigDecimal getPrice() { return price; }
}
