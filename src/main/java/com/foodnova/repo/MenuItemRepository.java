package com.foodnova.repo;

import com.foodnova.domain.MenuItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    List<MenuItem> findByCanteenIdOrderById(Long canteenId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MenuItem m join fetch m.station where m.id in :ids order by m.id")
    List<MenuItem> lockAll(@Param("ids") Collection<Long> ids);
}
