package com.team.edumarket.controller;

import com.team.edumarket.dto.AddCompetitorPriceRequest;
import com.team.edumarket.dto.CompetitorBenchmarkReport;
import com.team.edumarket.model.CompetitorPrice;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.CompetitorBenchmarkService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/benchmarks")
public class CompetitorBenchmarkController {

    private final CompetitorBenchmarkService benchmarkService;

    public CompetitorBenchmarkController(CompetitorBenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @GetMapping
    public List<CompetitorBenchmarkReport> listAllBenchmarks(Authentication authentication) {
        if (authentication == null) {
            return benchmarkService.getAllBenchmarks();
        }
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (SecurityUtils.isAdmin(claims)) {
            return benchmarkService.getAllBenchmarks();
        }
        return benchmarkService.getBenchmarksForInstructor(claims.userId());
    }

    @GetMapping("/course/{courseId}")
    public CompetitorBenchmarkReport getCourseBenchmark(
            @PathVariable Long courseId,
            Authentication authentication
    ) {
        if (authentication == null) {
            return benchmarkService.getBenchmarkForCourse(courseId);
        }
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return benchmarkService.getBenchmarkForCourse(
                courseId,
                SecurityUtils.isAdmin(claims) ? null : claims.userId()
        );
    }

    @PostMapping
    public CompetitorPrice addCompetitorPrice(
            @RequestBody AddCompetitorPriceRequest request,
            Authentication authentication
    ) {
        if (authentication == null) {
            return benchmarkService.addCompetitorPrice(request);
        }
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        return benchmarkService.addCompetitorPrice(
                request,
                SecurityUtils.isAdmin(claims) ? null : claims.userId()
        );
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<Void> deleteCompetitorPrice(
            @PathVariable Long recordId,
            Authentication authentication
    ) {
        if (authentication == null) {
            benchmarkService.deleteCompetitorPrice(recordId);
        } else {
            TokenClaims claims = SecurityUtils.requireClaims(authentication);
            benchmarkService.deleteCompetitorPrice(
                    recordId,
                    SecurityUtils.isAdmin(claims) ? null : claims.userId()
            );
        }
        return ResponseEntity.noContent().build();
    }
}
