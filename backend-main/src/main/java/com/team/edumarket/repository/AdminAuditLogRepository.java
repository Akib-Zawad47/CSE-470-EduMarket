package com.team.edumarket.repository;

import com.team.edumarket.model.AdminAuditLog;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {

    List<AdminAuditLog> findAllByOrderByCreatedAtDescAuditIdDesc(Pageable pageable);

    List<AdminAuditLog> findByTargetTypeOrderByCreatedAtDescAuditIdDesc(String targetType, Pageable pageable);

    List<AdminAuditLog> findByActionOrderByCreatedAtDescAuditIdDesc(String action, Pageable pageable);

    List<AdminAuditLog> findByActionAndTargetTypeOrderByCreatedAtDescAuditIdDesc(
            String action,
            String targetType,
            Pageable pageable
    );
}
