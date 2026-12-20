package com.edumarket.core.repositories;

import com.edumarket.core.models.CompetitorPrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CompetitorPriceRepository extends JpaRepository<CompetitorPrice, Long> {

    List<CompetitorPrice> findByCourseIdOrderByCompetitorPriceAsc(Long courseId);

    List<CompetitorPrice> findAllByOrderByRecordedAtDesc();
}
