package com.foodnova.repo;

import com.foodnova.domain.DemandFact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DemandFactRepository extends JpaRepository<DemandFact, Long> {
    @Modifying
    @Query("delete from DemandFact d where d.orderId = :orderId")
    int deleteByOrderId(@Param("orderId") Long orderId);
}
