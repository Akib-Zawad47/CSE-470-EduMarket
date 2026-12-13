package com.team.edumarket.repository;

import com.team.edumarket.model.Affiliate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AffiliateRepository extends JpaRepository<Affiliate, Long> {

    Optional<Affiliate> findByReferralCodeIgnoreCase(String referralCode);

    List<Affiliate> findByParentAffiliateId(Long parentAffiliateId);

    List<Affiliate> findAllByOrderByUserIdAsc();

    @Query(value = "SELECT name FROM users WHERE user_id = :userId", nativeQuery = true)
    Optional<String> findUserNameById(@Param("userId") Long userId);
}
