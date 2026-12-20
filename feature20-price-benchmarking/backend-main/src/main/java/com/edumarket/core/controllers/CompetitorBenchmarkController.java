package com.edumarket.core.controllers;

import com.edumarket.core.dto.AddCompetitorPriceRequest;
import com.edumarket.core.dto.CompetitorBenchmarkReport;
import com.edumarket.core.models.CompetitorPrice;
import com.edumarket.core.services.CompetitorBenchmarkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/benchmarks")
@CrossOrigin(origins = "http://localhost:5173")
public class CompetitorBenchmarkController {

    private final CompetitorBenchmarkService benchmarkService;

    public CompetitorBenchmarkController(CompetitorBenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @GetMapping
    public List<CompetitorBenchmarkReport> listAllBenchmarks() {
        return benchmarkService.getAllBenchmarks();
    }

    @GetMapping("/course/{courseId}")
    public CompetitorBenchmarkReport getCourseBenchmark(@PathVariable Long courseId) {
        return benchmarkService.getBenchmarkForCourse(courseId);
    }

    @PostMapping
    public CompetitorPrice addCompetitorPrice(@RequestBody AddCompetitorPriceRequest request) {
        return benchmarkService.addCompetitorPrice(request);
    }

    @DeleteMapping("/{recordId}")
    public ResponseEntity<Void> deleteCompetitorPrice(@PathVariable Long recordId) {
        benchmarkService.deleteCompetitorPrice(recordId);
        return ResponseEntity.noContent().build();
    }
}
