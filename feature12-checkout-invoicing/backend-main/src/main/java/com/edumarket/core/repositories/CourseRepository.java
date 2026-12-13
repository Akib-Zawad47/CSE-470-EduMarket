package com.edumarket.core.repositories;

import com.edumarket.core.dto.CourseCatalogDto;
import com.edumarket.core.models.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    @Query(value = """
            SELECT c.course_id AS courseId,
                   c.title AS title,
                   c.description AS description,
                   c.level AS level,
                   c.price AS price,
                   COALESCE(u.name, 'EduMarket Instructor') AS instructorName,
                   eb.coupon_code AS earlyBirdCode,
                   eb.discount_value AS earlyBirdDiscount
            FROM courses c
            LEFT JOIN users u ON u.user_id = c.instructor_id
            LEFT JOIN LATERAL (
                SELECT p.coupon_code, p.discount_value
                FROM promotions p
                WHERE p.course_id = c.course_id
                  AND p.type = 'EARLY_BIRD'
                  AND p.status = 'ACTIVE'
                  AND p.start_date <= CURRENT_DATE
                  AND p.expiry_date >= CURRENT_DATE
                ORDER BY p.discount_value DESC
                LIMIT 1
            ) eb ON TRUE
            ORDER BY c.course_id ASC
            """, nativeQuery = true)
    List<CourseCatalogDto> findAllCatalogCourses();
}
