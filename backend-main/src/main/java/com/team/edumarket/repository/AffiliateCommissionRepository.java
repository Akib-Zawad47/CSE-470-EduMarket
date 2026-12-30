package com.team.edumarket.repository;

import com.team.edumarket.model.AffiliateCommission;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AffiliateCommissionRepository extends JpaRepository<AffiliateCommission, Long> {

    boolean existsByAffiliateIdAndPaymentIdAndTier(Long affiliateId, Long paymentId, Short tier);

    List<AffiliateCommission> findByAffiliateIdOrderByCreatedAtDesc(Long affiliateId);

    List<AffiliateCommission> findByPaymentId(Long paymentId);

    @Query("SELECT COALESCE(SUM(ac.commissionAmount), 0) FROM AffiliateCommission ac "
            + "WHERE ac.affiliateId = :affiliateId AND ac.tier = :tier AND ac.status <> 'REVERSED'")
    BigDecimal sumEarnedByAffiliateAndTier(@Param("affiliateId") Long affiliateId, @Param("tier") Short tier);
}
