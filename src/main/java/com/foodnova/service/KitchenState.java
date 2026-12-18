package com.foodnova.service;

import com.foodnova.domain.Batch;
import com.foodnova.domain.BatchStatus;
import com.foodnova.domain.Station;
import com.foodnova.repo.BatchRepository;
import com.foodnova.repo.StationRepository;
import com.foodnova.scheduler.OpenBatch;
import com.foodnova.scheduler.StationLoad;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Builds the scheduler's station snapshot from today's persisted batches. */
@Service
public class KitchenState {
    private final StationRepository stations;
    private final BatchRepository batches;

    public KitchenState(StationRepository stations, BatchRepository batches) {
        this.stations = stations;
        this.batches = batches;
    }

    public Map<Long, StationLoad> load(Long canteenId, LocalDate date) {
        Map<Long, StationLoad> out = new HashMap<>();
        LocalDateTime dayStart = date.atStartOfDay();
        for (Station st : stations.findByCanteenIdOrderById(canteenId)) {
            LocalDateTime[] free = new LocalDateTime[st.getUnits()];
            Arrays.fill(free, dayStart);
            List<OpenBatch> open = new ArrayList<>();
            for (Batch b : batches.findByStationIdAndBatchDateOrderByStartAt(st.getId(), date)) {
                int unit = Math.min(Math.max(b.getUnitNo() - 1, 0), st.getUnits() - 1);
                if (b.getFinishAt().isAfter(free[unit])) free[unit] = b.getFinishAt();
                if (b.getStatus() == BatchStatus.OPEN && b.getFilled() > 0) {
                    open.add(new OpenBatch(b.getId(), b.getMenuItem().getId(), unit, b.getStartAt(),
                            b.getFinishAt(), b.getCapacity(), b.getFilled()));
                }
            }
            out.put(st.getId(), new StationLoad(st.getId(), free, open));
        }
        return out;
    }
}
