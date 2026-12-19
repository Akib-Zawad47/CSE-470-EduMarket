package com.edumarket.core.services;

import com.edumarket.core.dto.AddCompetitorPriceRequest;
import com.edumarket.core.dto.CompetitorBenchmarkReport;
import com.edumarket.core.dto.CompetitorEntryDto;
import com.edumarket.core.models.CompetitorPrice;
import com.edumarket.core.models.Course;
import com.edumarket.core.repositories.CompetitorPriceRepository;
import com.edumarket.core.repositories.CourseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class CompetitorBenchmarkService {

    private static final BigDecimal COMPETITIVE_BAND_PERCENT = new BigDecimal("5.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final CompetitorPriceRepository competitorPriceRepository;
    private final CourseRepository courseRepository;

    public CompetitorBenchmarkService(CompetitorPriceRepository competitorPriceRepository,
                                      CourseRepository courseRepository) {
        this.competitorPriceRepository = competitorPriceRepository;
        this.courseRepository = courseRepository;
    }

    public List<CompetitorBenchmarkReport> getAllBenchmarks() {
        return courseRepository.findAll()
                .stream()
                .map(this::buildReportForCourse)
                .toList();
    }

    public CompetitorBenchmarkReport getBenchmarkForCourse(Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new IllegalArgumentException("Course not found"));
        return buildReportForCourse(course);
    }

    @Transactional
    public CompetitorPrice addCompetitorPrice(AddCompetitorPriceRequest request) {
        if (request.getCourseId() == null || !courseRepository.existsById(request.getCourseId())) {
            throw new IllegalArgumentException("Valid courseId is required");
        }
        if (request.getCompetitorName() == null || request.getCompetitorName().isBlank()) {
            throw new IllegalArgumentException("Competitor name is required");
        }
        if (request.getCompetitorPrice() == null || request.getCompetitorPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Competitor price must be 0 or greater");
        }

        String url = request.getCompetitionUrl() == null ? "" : request.getCompetitionUrl().trim();
        if (!url.isEmpty() && !url.matches("(?i)^https?://\\S+$")) {
            throw new IllegalArgumentException("Competition URL must start with http:// or https://");
        }

        CompetitorPrice entry = new CompetitorPrice();
        entry.setCourseId(request.getCourseId());
        entry.setCompetitorName(request.getCompetitorName().trim());
        entry.setCompetitorPrice(request.getCompetitorPrice().setScale(2, RoundingMode.HALF_UP));
        entry.setCompetitionUrl(url.isEmpty() ? null : url);
        return competitorPriceRepository.save(entry);
    }

    @Transactional
    public void deleteCompetitorPrice(Long recordId) {
        if (!competitorPriceRepository.existsById(recordId)) {
            throw new IllegalArgumentException("Competitor price record not found");
        }
        competitorPriceRepository.deleteById(recordId);
    }

    private CompetitorBenchmarkReport buildReportForCourse(Course course) {
        BigDecimal eduPrice = course.getPrice().setScale(2, RoundingMode.HALF_UP);
        List<CompetitorPrice> records =
                competitorPriceRepository.findByCourseIdOrderByCompetitorPriceAsc(course.getCourseId());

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
                    + avg + "). Strong value advantage; consider targeted promotions or raising price slightly.";
        } else if (pctFromAvg.compareTo(COMPETITIVE_BAND_PERCENT) > 0) {
            position = "EXPENSIVE";
            recommendation = "EduMarket is " + pctFromAvg + "% above the market average ("
                    + avg + "). Consider early-bird or bundle discounts to stay competitive.";
        } else {
            position = "COMPETITIVE";
            recommendation = "EduMarket is aligned within +/-5% of the market average ("
                    + avg + "). Maintain current pricing and highlight unique course features.";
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
