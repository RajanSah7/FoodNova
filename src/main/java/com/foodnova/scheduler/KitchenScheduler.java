package com.foodnova.scheduler;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Greedy earliest-feasible-start scheduler. Pure: no I/O, no clock, no Spring.
 *
 * For each cart line, compare two options and take the one that finishes first:
 * 1. Join an open batch of the same item on its station. It must not have started
 *    cooking (start >= now - 1 min grace; the caller passes only OPEN batches), must have room, and must not finish before the slot
 *    opens, or food would sit waiting.
 * 2. Open a new batch on the station's earliest-free unit:
 *    start = max(unit free, slot start, now), finish = start + prep time.
 * Quantity beyond one batch's room spills into further batches.
 * Order ready = max(item finishes) + buffer.
 *
 * Different stations run in parallel, so tea can finish before dosa from the same
 * order. The order is ready when its slowest item is.
 */
public class KitchenScheduler {
    /** A batch planned to start this recently can still take items (food goes on the griddle together). */
    public static final int JOIN_GRACE_MIN = 1;

    public SchedulePlan schedule(List<CartLine> lines, Map<Long, StationLoad> loads,
                                 LocalDateTime slotStart, LocalDateTime now, int bufferMin) {
        if (lines.isEmpty()) throw new IllegalArgumentException("empty cart");

        Map<Long, StationLoad> work = new HashMap<>();
        loads.forEach((id, l) -> work.put(id, l.copy()));

        LocalDateTime notBefore = max(slotStart, now);
        List<LinePlan> plans = new ArrayList<>();
        LocalDateTime lastFinish = null;

        for (CartLine line : lines) {
            StationLoad station = work.get(line.stationId());
            if (station == null) throw new IllegalArgumentException("no load for station " + line.stationId());

            List<Allocation> allocs = new ArrayList<>();
            int remaining = line.qty();
            while (remaining > 0) {
                OpenBatch join = bestJoinable(station, line, slotStart, now);
                int unit = station.earliestUnit();
                LocalDateTime newStart = max(station.unitFreeAt(unit), notBefore);
                LocalDateTime newFinish = newStart.plusMinutes(line.prepMin());

                if (join != null && !join.finishAt().isAfter(newFinish)) {
                    int take = Math.min(join.room(), remaining);
                    join.add(take);
                    allocs.add(new Allocation(line.menuItemId(), line.stationId(), join.unitIndex(), join.batchId(),
                            true, join.startAt(), join.finishAt(), take, join.capacity()));
                    remaining -= take;
                } else {
                    int take = Math.min(line.batchSize(), remaining);
                    OpenBatch created = new OpenBatch(null, line.menuItemId(), unit, newStart, newFinish,
                            line.batchSize(), take);
                    station.mutableBatches().add(created);
                    station.occupy(unit, newFinish);
                    allocs.add(new Allocation(line.menuItemId(), line.stationId(), unit, null,
                            false, newStart, newFinish, take, line.batchSize()));
                    remaining -= take;
                }
            }
            LinePlan lp = new LinePlan(line, List.copyOf(allocs));
            plans.add(lp);
            lastFinish = lastFinish == null ? lp.finishAt() : max(lastFinish, lp.finishAt());
        }

        return new SchedulePlan(List.copyOf(plans), lastFinish, lastFinish.plusMinutes(bufferMin), Map.copyOf(work));
    }

    /** Earliest-finishing open batch of this item that can still take more. */
    private OpenBatch bestJoinable(StationLoad station, CartLine line, LocalDateTime slotStart, LocalDateTime now) {
        OpenBatch best = null;
        for (OpenBatch b : station.mutableBatches()) {
            if (b.menuItemId() != line.menuItemId() || b.room() <= 0) continue;
            if (b.startAt().isBefore(now.minusMinutes(JOIN_GRACE_MIN))) continue;  // already cooking
            if (b.finishAt().isBefore(slotStart)) continue;   // would sit before pickup window
            if (best == null || b.finishAt().isBefore(best.finishAt())) best = b;
        }
        return best;
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
