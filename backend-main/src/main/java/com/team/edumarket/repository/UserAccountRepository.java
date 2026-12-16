package com.team.edumarket.repository;

import com.team.edumarket.model.UserAccount;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    List<UserAccount> findByRoleOrderByNameAsc(String role);
}
