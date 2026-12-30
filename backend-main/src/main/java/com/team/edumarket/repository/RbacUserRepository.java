package com.team.edumarket.repository;

import com.team.edumarket.model.RbacUser;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RbacUserRepository extends JpaRepository<RbacUser, Long> {

    Optional<RbacUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRoleIgnoreCase(String role);

    List<RbacUser> findAllByOrderByCreatedAtDesc();

    @Modifying
    @Query("UPDATE RbacUser u SET u.tokenVersion = u.tokenVersion + 1 WHERE u.userId = :userId")
    int incrementTokenVersion(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO students (user_id, role, major, level, reward_points)
            VALUES (:userId, 'STUDENT', :major, :level, 0)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertStudentSubtype(
            @Param("userId") Long userId,
            @Param("major") String major,
            @Param("level") String level
    );

    @Modifying
    @Query(value = """
            INSERT INTO instructors (user_id, role, bio, avg_rating)
            VALUES (:userId, 'INSTRUCTOR', :bio, 0.00)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertInstructorSubtype(
            @Param("userId") Long userId,
            @Param("bio") String bio
    );

    @Modifying
    @Query(value = """
            INSERT INTO admins (user_id, role)
            VALUES (:userId, 'ADMIN')
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertAdminSubtype(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO affiliates (user_id, role, referral_code, commission_rate, status)
            VALUES (:userId, 'AFFILIATE', :referralCode, 10.00, 'PENDING')
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertAffiliateSubtype(
            @Param("userId") Long userId,
            @Param("referralCode") String referralCode
    );
}
