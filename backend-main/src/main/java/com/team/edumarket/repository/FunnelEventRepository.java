package com.team.edumarket.repository;

import com.team.edumarket.model.FunnelEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FunnelEventRepository extends JpaRepository<FunnelEvent, Long> {
}