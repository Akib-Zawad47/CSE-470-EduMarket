package com.edumarket.core.repositories;

import com.edumarket.core.models.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    Optional<Promotion> findByCouponCodeIgnoreCase(String couponCode);

    @Query("SELECT p FROM Promotion p WHERE p.courseId = :courseId AND p.status = 'ACTIVE' "
            + "AND p.startDate <= :today AND p.expiryDate >= :today")
    List<Promotion> findActiveForCourse(@Param("courseId") Long courseId,
                                        @Param("today") LocalDate today);

    @Query("SELECT p FROM Promotion p WHERE p.status = 'ACTIVE' "
            + "AND p.startDate <= :today AND p.expiryDate >= :today ORDER BY p.promotionId ASC")
    List<Promotion> findAllActiveOn(@Param("today") LocalDate today);
}
