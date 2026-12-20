package com.edumarket.core.services;

import com.edumarket.core.dto.CompetitorBenchmarkReport;
import com.edumarket.core.models.CompetitorPrice;
import com.edumarket.core.models.Course;
import com.edumarket.core.repositories.CompetitorPriceRepository;
import com.edumarket.core.repositories.CourseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompetitorBenchmarkServiceTest {

    @Mock
    private CompetitorPriceRepository competitorPriceRepository;

    @Mock
    private CourseRepository courseRepository;

    @InjectMocks
    private CompetitorBenchmarkService benchmarkService;

    @Test
    void calculatesBenchmarkMetricsAndCheaperPosition() {
        Course course = new Course();
        course.setCourseId(1L);
        course.setTitle("Full-Stack Web Development");
        course.setPrice(new BigDecimal("4000.00"));

        CompetitorPrice udemy = new CompetitorPrice();
        udemy.setCourseId(1L);
        udemy.setCompetitorName("Udemy");
        udemy.setCompetitorPrice(new BigDecimal("4500.00"));

        CompetitorPrice coursera = new CompetitorPrice();
        coursera.setCourseId(1L);
        coursera.setCompetitorName("Coursera");
        coursera.setCompetitorPrice(new BigDecimal("5500.00"));

        when(courseRepository.findById(1L)).thenReturn(Optional.of(course));
        when(competitorPriceRepository.findByCourseIdOrderByCompetitorPriceAsc(1L))
                .thenReturn(List.of(udemy, coursera));

        CompetitorBenchmarkReport report = benchmarkService.getBenchmarkForCourse(1L);

        assertEquals(new BigDecimal("5000.00"), report.getAverageCompetitorPrice());
        assertEquals(new BigDecimal("4500.00"), report.getLowestCompetitorPrice());
        assertEquals(new BigDecimal("5500.00"), report.getHighestCompetitorPrice());
        assertEquals(new BigDecimal("-1000.00"), report.getPriceDifferenceFromAverage());
        assertEquals(new BigDecimal("-20.00"), report.getPercentageDifferenceFromAverage());
        assertEquals("CHEAPER", report.getMarketPosition());
    }

    @Test
    void returnsNoDataWhenNoCompetitorsTracked() {
        Course course = new Course();
        course.setCourseId(2L);
        course.setTitle("Spring Boot");
        course.setPrice(new BigDecimal("5500.00"));

        when(courseRepository.findById(2L)).thenReturn(Optional.of(course));
        when(competitorPriceRepository.findByCourseIdOrderByCompetitorPriceAsc(2L)).thenReturn(List.of());

        CompetitorBenchmarkReport report = benchmarkService.getBenchmarkForCourse(2L);

        assertEquals("NO_DATA", report.getMarketPosition());
        assertEquals(0, report.getCompetitorCount());
    }
}
