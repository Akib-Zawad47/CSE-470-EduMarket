package com.team.edumarket.repository;

import com.team.edumarket.dto.StudentRowProjection;
import com.team.edumarket.model.StudentAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentAccountRepository extends JpaRepository<StudentAccount, Long> {

    @Query(value = """
            SELECT s.user_id AS userId,
                   u.name AS name,
                   u.email AS email,
                   s.major AS major,
                   s.level AS level,
                   s.reward_points AS rewardPoints
            FROM students s
            JOIN users u ON u.user_id = s.user_id
            ORDER BY s.user_id ASC
            """, nativeQuery = true)
    List<StudentRowProjection> findAllStudentRows();

    @Query(value = """
            SELECT s.user_id AS userId,
                   u.name AS name,
                   u.email AS email,
                   s.major AS major,
                   s.level AS level,
                   s.reward_points AS rewardPoints
            FROM students s
            JOIN users u ON u.user_id = s.user_id
            WHERE s.user_id = :userId
            """, nativeQuery = true)
    Optional<StudentRowProjection> findStudentRowById(@Param("userId") Long userId);
}
