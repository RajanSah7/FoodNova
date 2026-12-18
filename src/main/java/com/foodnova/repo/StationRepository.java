package com.foodnova.repo;

import com.foodnova.domain.Station;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StationRepository extends JpaRepository<Station, Long> {
    List<Station> findByCanteenIdOrderById(Long canteenId);
}
