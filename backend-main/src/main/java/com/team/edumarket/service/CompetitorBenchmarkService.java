package com.team.edumarket.service;

import com.team.edumarket.dto.AddCompetitorPriceRequest;
import com.team.edumarket.dto.CompetitorBenchmarkReport;
import com.team.edumarket.dto.CompetitorEntryDto;
import com.team.edumarket.model.CompetitorPrice;
import com.team.edumarket.model.Course;
import com.team.edumarket.repository.CompetitorPriceRepository;
import com.team.edumarket.repository.CourseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CompetitorBenchmarkService {

    private static final BigDecimal COMPETITIVE_BAND_PERCENT = new BigDecimal("5.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAX_COMPETITOR_PRICE = new BigDecimal("10000000.00");

    private final CompetitorPriceRepository competitorPriceRepository;
    private final CourseRepository courseRepository;

    public CompetitorBenchmarkService(CompetitorPriceRepository competitorPriceRepository,
                                      CourseRepository courseRepository) {
        this.competitorPriceRepository = competitorPriceRepository;
        this.courseRepository = courseRepository;
    }

    /**
     * Fetches all courses and competitor prices in 2 queries total (no N+1 per course).
     */
    @Transactional(readOnly = true)
    public List<CompetitorBenchmarkReport> getAllBenchmarks() {
        List<Course> courses = courseRepository.findAll();
        return buildReportsBatched(courses);
    }

    /**
     * Instructor-scoped benchmark list (only courses owned by the signed-in instructor, no N+1).
     */
    @Transactional(readOnly = true)
    public List<CompetitorBenchmarkReport> getBenchmarksForInstructor(Long instructorId) {
        List<Course> ownedCourses = courseRepository.findAll().stream()
                .filter(c -> instructorId != null && instructorId.equals(c.getInstructorId()))
                .toList();
        return buildReportsBatched(ownedCourses);
    }

    public CompetitorBenchmarkReport getBenchmarkForCourse(Long courseId) {
        return getBenchmarkForCourse(courseId, null);
    }

    @Transactional(readOnly = true)
    public CompetitorBenchmarkReport getBenchmarkForCourse(Long courseId, Long requiredInstructorId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new IllegalArgumentException("Course not found"));
        enforceOwnerIfInstructor(course, requiredInstructorId);
        List<CompetitorPrice> records =
                competitorPriceRepository.findByCourseIdOrderByCompetitorPriceAsc(course.getCourseId());
        return buildReportForCourse(course, records);
    }

    @Transactional
    public CompetitorPrice addCompetitorPrice(AddCompetitorPriceRequest request) {
        return addCompetitorPrice(request, null);
    }

    @Transactional
    public CompetitorPrice addCompetitorPrice(AddCompetitorPriceRequest request, Long requiredInstructorId) {
        if (request == null || request.getCourseId() == null) {
            throw new IllegalArgumentException("Valid courseId is required");
        }
        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new IllegalArgumentException("Course not found: " + request.getCourseId()));
        enforceOwnerIfInstructor(course, requiredInstructorId);

        if (request.getCompetitorName() == null || request.getCompetitorName().isBlank()) {
            throw new IllegalArgumentException("Competitor name is required");
        }
        String name = request.getCompetitorName().trim();
        if (name.length() > 120) {
            throw new IllegalArgumentException("Competitor name must be 120 characters or fewer");
        }
        if (request.getCompetitorPrice() == null
                || request.getCompetitorPrice().compareTo(BigDecimal.ZERO) < 0
                || request.getCompetitorPrice().compareTo(MAX_COMPETITOR_PRICE) > 0) {
            throw new IllegalArgumentException("Competitor price must be between 0 and 10,000,000");
        }

        String url = request.getCompetitionUrl() == null ? "" : request.getCompetitionUrl().trim();
        if (!url.isEmpty()) {
            if (url.length() > 500 || url.startsWith("//") || !isValidHttpUrl(url)) {
                throw new IllegalArgumentException("Competition URL must be a valid http:// or https:// URL");
            }
        }

        CompetitorPrice entry = new CompetitorPrice();
        entry.setCourseId(request.getCourseId());
        entry.setCompetitorName(name);
        entry.setCompetitorPrice(request.getCompetitorPrice().setScale(2, RoundingMode.HALF_UP));
        entry.setCompetitionUrl(url.isEmpty() ? null : url);
        return competitorPriceRepository.save(entry);
    }

    @Transactional
    public void deleteCompetitorPrice(Long recordId) {
        deleteCompetitorPrice(recordId, null);
    }

    @Transactional
    public void deleteCompetitorPrice(Long recordId, Long requiredInstructorId) {
        CompetitorPrice existing = competitorPriceRepository.findById(recordId)
                .orElseThrow(() -> new IllegalArgumentException("Competitor price record not found"));
        if (requiredInstructorId != null) {
            Course course = courseRepository.findById(existing.getCourseId())
                    .orElseThrow(() -> new IllegalArgumentException("Course not found"));
            enforceOwnerIfInstructor(course, requiredInstructorId);
        }
        competitorPriceRepository.deleteById(recordId);
    }

    private void enforceOwnerIfInstructor(Course course, Long requiredInstructorId) {
        if (requiredInstructorId != null && !requiredInstructorId.equals(course.getInstructorId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Instructors may only view or manage competitor benchmarks for their own courses.");
        }
    }

    private boolean isValidHttpUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (Exception ex) {
            return false;
        }
    }

    private List<CompetitorBenchmarkReport> buildReportsBatched(List<Course> courses) {
        if (courses.isEmpty()) {
            return List.of();
        }
        Map<Long, List<CompetitorPrice>> byCourse = competitorPriceRepository.findAll().stream()
                .collect(Collectors.groupingBy(CompetitorPrice::getCourseId));

        return courses.stream()
                .map(course -> {
                    List<CompetitorPrice> records = byCourse.getOrDefault(course.getCourseId(), List.of()).stream()
                            .sorted(Comparator.comparing(CompetitorPrice::getCompetitorPrice))
                            .toList();
                    return buildReportForCourse(course, records);
                })
                .toList();
    }

    private CompetitorBenchmarkReport buildReportForCourse(Course course, List<CompetitorPrice> records) {
        BigDecimal eduPrice = course.getPrice().setScale(2, RoundingMode.HALF_UP);

        if (records.isEmpty()) {
            return new CompetitorBenchmarkReport(
                    course.getCourseId(),
                    course.getTitle(),
                    eduPrice,
                    0,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    "NO_DATA",
                    "No competitor prices recorded yet for this course. Add competitor listings to benchmark.",
                    List.of()
            );
        }

        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal lowest = null;
        BigDecimal highest = null;
        List<CompetitorEntryDto> entryDtos = new ArrayList<>();

        for (CompetitorPrice r : records) {
            BigDecimal compPrice = r.getCompetitorPrice().setScale(2, RoundingMode.HALF_UP);
            sum = sum.add(compPrice);
            if (lowest == null || compPrice.compareTo(lowest) < 0) {
                lowest = compPrice;
            }
            if (highest == null || compPrice.compareTo(highest) > 0) {
                highest = compPrice;
            }

            BigDecimal diff = eduPrice.subtract(compPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal pctDiff = compPrice.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : diff.multiply(ONE_HUNDRED).divide(compPrice, 2, RoundingMode.HALF_UP);

            entryDtos.add(new CompetitorEntryDto(
                    r.getRecordId(),
                    r.getCompetitorName(),
                    compPrice,
                    r.getCompetitionUrl(),
                    diff,
                    pctDiff,
                    r.getRecordedAt()
            ));
        }

        BigDecimal avg = sum.divide(BigDecimal.valueOf(records.size()), 2, RoundingMode.HALF_UP);
        BigDecimal diffFromAvg = eduPrice.subtract(avg).setScale(2, RoundingMode.HALF_UP);
        BigDecimal pctFromAvg = avg.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : diffFromAvg.multiply(ONE_HUNDRED).divide(avg, 2, RoundingMode.HALF_UP);

        String position;
        String recommendation;
        if (pctFromAvg.compareTo(COMPETITIVE_BAND_PERCENT.negate()) < 0) {
            position = "CHEAPER";
            recommendation = "EduMarket is " + pctFromAvg.abs() + "% cheaper than the market average ("
                    + avg + " BDT). Strong value advantage; consider targeted promotions or raising price slightly.";
        } else if (pctFromAvg.compareTo(COMPETITIVE_BAND_PERCENT) > 0) {
            position = "EXPENSIVE";
            recommendation = "EduMarket is " + pctFromAvg + "% above the market average ("
                    + avg + " BDT). Consider early-bird or bundle discounts to stay competitive.";
        } else {
            position = "COMPETITIVE";
            recommendation = "EduMarket is aligned within +/-5% of the market average ("
                    + avg + " BDT). Maintain current pricing and highlight unique course features.";
        }

        return new CompetitorBenchmarkReport(
                course.getCourseId(),
                course.getTitle(),
                eduPrice,
                records.size(),
                avg,
                lowest,
                highest,
                diffFromAvg,
                pctFromAvg,
                position,
                recommendation,
                entryDtos
        );
    }
}
