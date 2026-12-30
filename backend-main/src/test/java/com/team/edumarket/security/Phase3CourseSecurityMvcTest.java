package com.team.edumarket.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.team.edumarket.config.SecurityConfig;
import com.team.edumarket.controller.AdminController;
import com.team.edumarket.controller.CourseController;
import com.team.edumarket.dto.CourseRevisionDto;
import com.team.edumarket.dto.CourseSummaryDto;
import com.team.edumarket.dto.InstructorCourseDto;
import com.team.edumarket.model.RbacUser;
import com.team.edumarket.repository.RbacUserRepository;
import com.team.edumarket.service.AdminPortalService;
import com.team.edumarket.service.CourseService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        CourseController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        TokenService.class,
        BearerTokenAuthenticationFilter.class,
        RateLimitingFilter.class,
        WorkspaceAccessInterceptor.class
})
@TestPropertySource(properties = {
        "app.security.token-secret=test-only-256-bit-signing-key-for-edumarket-phase3-course-tests-0123456789",
        "app.security.rate-limit.enabled=false"
})
class Phase3CourseSecurityMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private RbacUserRepository rbacUserRepository;
    @MockitoBean private CourseService courseService;
    @MockitoBean private AdminPortalService adminPortalService;

    private String adminToken;
    private String instructorToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        String bcrypt = passwordEncoder.encode("StrongPass123!");
        RbacUser admin = buildUser(1L, "Admin", "admin@edumarket.test", "ADMIN", bcrypt);
        RbacUser instructor = buildUser(2L, "Rahim", "rahim@edumarket.test", "INSTRUCTOR", bcrypt);
        RbacUser student = buildUser(4L, "Tanvir", "tanvir@edumarket.test", "STUDENT", bcrypt);

        when(rbacUserRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(rbacUserRepository.findById(2L)).thenReturn(Optional.of(instructor));
        when(rbacUserRepository.findById(4L)).thenReturn(Optional.of(student));

        adminToken = tokenService.generateToken(1L, admin.getEmail(), "ADMIN", 0);
        instructorToken = tokenService.generateToken(2L, instructor.getEmail(), "INSTRUCTOR", 0);
        studentToken = tokenService.generateToken(4L, student.getEmail(), "STUDENT", 0);
    }

    @Test
    void publicCatalogReturnsEnrichedCoursesWhileInstructorEndpointsRequireInstructorRole() throws Exception {
        when(courseService.listCourses()).thenReturn(List.of(
                new CourseSummaryDto(1L, "Full-Stack Web", "Desc", "Beginner", new BigDecimal("4500.00"),
                        2L, "Rahim Uddin", 4.7, 12L, 40L)
        ));
        when(courseService.listInstructorCourses(2L)).thenReturn(List.of());
        when(courseService.createCourse(eq(2L), any())).thenReturn(
                new InstructorCourseDto(99L, 2L, "New Course", "Desc", "Beginner", new BigDecimal("3000.00"),
                        "PENDING", true, null, null, null, null, null, 0L, null, null, null, null)
        );

        // Public GET /api/courses works without auth
        mockMvc.perform(get("/api/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].level").value("Beginner"))
                .andExpect(jsonPath("$[0].instructorName").value("Rahim Uddin"))
                .andExpect(jsonPath("$[0].avgRating").value(4.7));

        // Unauthenticated GET /api/courses/mine -> 401
        mockMvc.perform(get("/api/courses/mine")).andExpect(status().isUnauthorized());

        // Student & Admin cannot call instructor authoring endpoints -> 403
        mockMvc.perform(get("/api/courses/mine").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Nope\",\"price\":100}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"AdminCourse\",\"price\":100}"))
                .andExpect(status().isForbidden());

        // Instructor succeeds -> 200 / 201
        mockMvc.perform(get("/api/courses/mine").header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + instructorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New Course\",\"description\":\"Desc\",\"level\":\"Beginner\",\"price\":3000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"));
    }

    @Test
    void adminRevisionApprovalEndpointsRequireAdminRole() throws Exception {
        CourseRevisionDto revDto = new CourseRevisionDto(
                55L, 1L, 2L, "Rahim", "Old", "Old desc", "Beginner", new BigDecimal("4500.00"),
                "New", "New desc", "Intermediate", new BigDecimal("5000.00"), "Update", "APPROVED",
                null, 1L, "Admin", null, "Approved"
        );
        when(adminPortalService.listCourseRevisions("PENDING_REVIEW")).thenReturn(List.of());
        when(adminPortalService.approveCourseRevision(eq(55L), eq(1L), any())).thenReturn(revDto);

        // Instructor cannot approve own revision -> 403
        mockMvc.perform(post("/api/admin/course-revisions/55/approve")
                        .header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isForbidden());

        // Student cannot list revisions -> 403
        mockMvc.perform(get("/api/admin/course-revisions?status=PENDING_REVIEW")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Admin can list and approve -> 200
        mockMvc.perform(get("/api/admin/course-revisions?status=PENDING_REVIEW")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/course-revisions/55/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Looks great\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    private RbacUser buildUser(Long id, String name, String email, String role, String hash) {
        RbacUser u = new RbacUser();
        u.setUserId(id);
        u.setName(name);
        u.setEmail(email);
        u.setRole(role);
        u.setApprovalStatus("APPROVED");
        u.setAccountStatus("ACTIVE");
        u.setPasswordHash(hash);
        u.setTokenVersion(0);
        return u;
    }
}
