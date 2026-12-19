package com.edumarket.core.services;

import com.edumarket.core.dto.CourseSummaryDto;
import com.edumarket.core.repositories.CourseRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CourseService {

    private final CourseRepository courseRepository;

    public CourseService(CourseRepository courseRepository) {
        this.courseRepository = courseRepository;
    }

    public List<CourseSummaryDto> listCourses() {
        return courseRepository.findAll()
                .stream()
                .map(c -> new CourseSummaryDto(c.getCourseId(), c.getTitle(), c.getPrice()))
                .toList();
    }
}
