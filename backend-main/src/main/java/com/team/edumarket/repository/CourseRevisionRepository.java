package com.team.edumarket.repository;

import com.team.edumarket.model.CourseRevision;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRevisionRepository extends JpaRepository<CourseRevision, Long> {

    List<CourseRevision> findByCourseIdOrderBySubmittedAtDesc(Long courseId);

    List<CourseRevision> findByCourseIdAndStatus(Long courseId, String status);

    Optional<CourseRevision> findFirstByCourseIdAndStatusOrderBySubmittedAtDesc(Long courseId, String status);

    List<CourseRevision> findByStatusOrderBySubmittedAtDesc(String status);

    List<CourseRevision> findAllByOrderBySubmittedAtDesc();
}
