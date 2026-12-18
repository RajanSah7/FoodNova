package com.foodnova.repo;

import com.foodnova.domain.Order;
import com.foodnova.domain.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByTrackCode(String trackCode);

    Optional<Order> findByCanteenIdAndOrderDateAndTokenNo(Long canteenId, LocalDate date, String tokenNo);

    Optional<Order> findByCanteenIdAndOrderDateAndSeqNo(Long canteenId, LocalDate date, int seqNo);

    List<Order> findTop20ByUserIdOrderByPlacedAtDesc(Long userId);

    List<Order> findTop20ByGuestSessionIdOrderByPlacedAtDesc(String guestSessionId);

    @Query("select o from Order o where o.canteen.id = :canteenId and o.orderDate = :date and o.status in :statuses order by o.estimatedReadyAt")
    List<Order> findByCanteenDateStatuses(@Param("canteenId") Long canteenId,
                                          @Param("date") LocalDate date,
                                          @Param("statuses") Collection<OrderStatus> statuses);

    long countByCanteenIdAndOrderDate(Long canteenId, LocalDate date);
}
