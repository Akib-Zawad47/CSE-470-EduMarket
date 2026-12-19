package com.edumarket.core.repositories;

import com.edumarket.core.models.AffiliateClick;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface AffiliateClickRepository extends JpaRepository<AffiliateClick, Long> {

    List<AffiliateClick> findByAffiliateIdOrderByClickedAtDesc(Long affiliateId);

    long countByAffiliateId(Long affiliateId);

    long countByAffiliateIdAndEnrollmentIdIsNotNull(Long affiliateId);
    boolean existsByEnrollmentId(Long enrollmentId);

    @Query(value = "SELECT COALESCE(SUM(p.amount), 0) "
            + "FROM affiliate_clicks ac "
            + "JOIN enrollments e ON e.enrollment_id = ac.enrollment_id "
            + "JOIN payments p ON p.enrollment_id = e.enrollment_id "
            + "WHERE ac.affiliate_id = :affiliateId AND p.payment_status = 'PAID'", nativeQuery = true)
    BigDecimal sumPaidRevenueForAffiliate(@Param("affiliateId") Long affiliateId);

    @Query(value = "SELECT COUNT(DISTINCT ac.click_id) "
            + "FROM affiliate_clicks ac "
            + "JOIN enrollments e ON e.enrollment_id = ac.enrollment_id "
            + "JOIN payments p ON p.enrollment_id = e.enrollment_id "
            + "WHERE ac.affiliate_id = :affiliateId AND p.payment_status = 'PAID'", nativeQuery = true)
    long countPaidConversionsForAffiliate(@Param("affiliateId") Long affiliateId);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM enrollments WHERE enrollment_id = :enrollmentId)", nativeQuery = true)
    boolean enrollmentExists(@Param("enrollmentId") Long enrollmentId);
}
