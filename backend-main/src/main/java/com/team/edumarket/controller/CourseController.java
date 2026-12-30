package com.team.edumarket.controller;

import com.team.edumarket.dto.AdminActionRequest;
import com.team.edumarket.dto.CourseSummaryDto;
import com.team.edumarket.dto.CourseWriteRequest;
import com.team.edumarket.dto.InstructorCourseDto;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.CourseService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    /** Public marketplace catalog (APPROVED + active + non-deleted courses only). */
    @GetMapping
    public List<CourseSummaryDto> list() {
        return courseService.listCourses();
    }

    /** Instructor's own courses across all lifecycle states (including staged revisions). */
    @GetMapping("/mine")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public List<InstructorCourseDto> listMine(Authentication authentication) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.listInstructorCourses(claims.userId());
    }

    /** Create a new course owned by the signed-in instructor (starts PENDING or DRAFT, never APPROVED). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public InstructorCourseDto create(
            @RequestBody CourseWriteRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.createCourse(claims.userId(), request);
    }

    /** Update an instructor-owned course (stages a revision if course is already APPROVED). */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public InstructorCourseDto update(
            @PathVariable Long id,
            @RequestBody CourseWriteRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.updateCourse(id, claims.userId(), request);
    }

    /** Submit or resubmit a DRAFT/REJECTED course for administrator review. */
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public InstructorCourseDto submit(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.submitCourse(id, claims.userId(), body != null ? body.reason() : null);
    }

    /** Archive/deactivate an instructor-owned course without breaking existing enrollments. */
    @PostMapping("/{id}/archive")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public InstructorCourseDto archive(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.archiveCourse(id, claims.userId(), body != null ? body.reason() : null);
    }

    /** Restore an archived course back to active status. */
    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public InstructorCourseDto restore(
            @PathVariable Long id,
            @RequestBody(required = false) AdminActionRequest body,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return courseService.restoreCourse(id, claims.userId(), body != null ? body.reason() : null);
    }
}
