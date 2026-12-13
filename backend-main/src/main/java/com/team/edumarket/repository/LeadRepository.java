package com.team.edumarket.repository;

import com.team.edumarket.model.Lead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeadRepository extends JpaRepository<Lead, Long> {

    List<Lead> findAllByOrderByScoreDescCreatedAtDesc();

    List<Lead> findByStageOrderByScoreDescCreatedAtDesc(String stage);

    long countByStage(String stage);
}
