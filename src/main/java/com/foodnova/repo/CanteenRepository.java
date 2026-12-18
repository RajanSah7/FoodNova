package com.foodnova.repo;

import com.foodnova.domain.Canteen;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CanteenRepository extends JpaRepository<Canteen, Long> {
    Optional<Canteen> findByCode(String code);
}
