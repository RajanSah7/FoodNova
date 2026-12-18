package com.foodnova.repo;

import com.foodnova.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    boolean existsByRegisterNo(String registerNo);

    Optional<User> findByRegisterNo(String registerNo);
}
