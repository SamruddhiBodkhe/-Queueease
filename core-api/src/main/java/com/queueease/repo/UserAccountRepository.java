package com.queueease.repo;

import com.queueease.domain.Role;
import com.queueease.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    List<UserAccount> findByOrganizationIdAndRole(Long orgId, Role role);

    List<UserAccount> findByOrganizationId(Long orgId);
}
