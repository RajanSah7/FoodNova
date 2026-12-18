package com.foodnova.repo;

import com.foodnova.domain.Batch;
import com.foodnova.domain.BatchStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface BatchRepository extends JpaRepository<Batch, Long> {
    List<Batch> findByStationIdAndBatchDateOrderByStartAt(Long stationId, LocalDate date);

    List<Batch> findByStationIdAndBatchDateAndStatusInOrderByStartAt(Long stationId, LocalDate date,
                                                                    Collection<BatchStatus> statuses);
}
