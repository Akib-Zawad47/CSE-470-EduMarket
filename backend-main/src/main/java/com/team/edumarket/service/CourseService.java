package com.team.edumarket.service;

import com.team.edumarket.dto.CourseSummaryDto;
import com.team.edumarket.repository.CourseRepository;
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
