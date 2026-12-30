package com.team.edumarket.repository;

import com.team.edumarket.model.CourseReviewHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseReviewHistoryRepository extends JpaRepository<CourseReviewHistory, Long> {

    List<CourseReviewHistory> findByCourseIdOrderByCreatedAtDesc(Long courseId);
}
