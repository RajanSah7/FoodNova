package com.foodnova.repo;

import com.foodnova.domain.OrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {
    List<OrderEvent> findByOrderIdOrderByCreatedAt(Long orderId);
}
