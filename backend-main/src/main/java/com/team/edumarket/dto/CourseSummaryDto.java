package com.team.edumarket.dto;

import java.math.BigDecimal;

public class CourseSummaryDto {

    private final Long courseId;
    private final String title;
    private final String description;
    private final String level;
    private final BigDecimal price;
    private final Long instructorId;
    private final String instructorName;
    private final double avgRating;
    private final long reviewCount;
    private final long studentCount;

    public CourseSummaryDto(Long courseId, String title, BigDecimal price) {
        this(courseId, title, null, null, price, null, null, 0.0, 0L, 0L);
    }

    public CourseSummaryDto(
            Long courseId,
            String title,
            String description,
            String level,
            BigDecimal price,
            Long instructorId,
            String instructorName,
            double avgRating,
            long reviewCount,
            long studentCount
    ) {
        this.courseId = courseId;
        this.title = title;
        this.description = description;
        this.level = level;
        this.price = price;
        this.instructorId = instructorId;
        this.instructorName = instructorName;
        this.avgRating = avgRating;
        this.reviewCount = reviewCount;
        this.studentCount = studentCount;
    }

    public Long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getLevel() { return level; }
    public BigDecimal getPrice() { return price; }
    public Long getInstructorId() { return instructorId; }
    public String getInstructorName() { return instructorName; }
    public double getAvgRating() { return avgRating; }
    public long getReviewCount() { return reviewCount; }
    public long getStudentCount() { return studentCount; }
}
