package com.edumarket.core.repositories;

import com.edumarket.core.models.Lead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeadRepository extends JpaRepository<Lead, Long> {

    List<Lead> findAllByOrderByScoreDescCreatedAtDesc();

    List<Lead> findByStageOrderByScoreDescCreatedAtDesc(String stage);

    long countByStage(String stage);
}
