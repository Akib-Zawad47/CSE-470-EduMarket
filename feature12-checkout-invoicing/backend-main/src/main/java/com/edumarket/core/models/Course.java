package com.edumarket.core.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

/**
 * Read-only JPA view of the existing "courses" table.
 */
@Entity
@Immutable
@Table(name = "courses")
public class Course {

    @Id
    @Column(name = "course_id")
    private Long courseId;

    @Column(name = "instructor_id", nullable = false)
    private Long instructorId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "level", length = 30)
    private String level;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    public Long getCourseId() { return courseId; }
    public Long getInstructorId() { return instructorId; }
    public String getTitle() { return title; }
    public String getLevel() { return level; }
    public BigDecimal getPrice() { return price; }
}
