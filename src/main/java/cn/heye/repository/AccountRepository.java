package cn.heye.repository;

import cn.heye.model.Account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    long countByRole(String role);

    Optional<Account> findByUsername(String username);

    List<Account> findByRoleOrderById(String role);

    List<Account> findByRoleAndEnabledTrueOrderById(String role);
}
