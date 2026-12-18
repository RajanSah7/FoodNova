package com.foodnova.scheduler;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Snapshot of one station: when each of its parallel units is next free, and
 * the batches planned on it that have not started cooking (so can still be joined).
 */
public final class StationLoad {
    private final long stationId;
    private final LocalDateTime[] unitFreeAt;   // index 0 = unit 1
    private final List<OpenBatch> openBatches;

    public StationLoad(long stationId, LocalDateTime[] unitFreeAt, List<OpenBatch> openBatches) {
        if (unitFreeAt.length == 0) throw new IllegalArgumentException("station needs at least one unit");
        this.stationId = stationId;
        this.unitFreeAt = unitFreeAt.clone();
        this.openBatches = new ArrayList<>(openBatches);
    }

    /** Convenience: every unit free from the same instant, no open batches. */
    public static StationLoad freeFrom(long stationId, int units, LocalDateTime freeAt) {
        LocalDateTime[] t = new LocalDateTime[units];
        Arrays.fill(t, freeAt);
        return new StationLoad(stationId, t, List.of());
    }

    public long stationId() { return stationId; }
    public int units() { return unitFreeAt.length; }
    public LocalDateTime unitFreeAt(int unitIndex) { return unitFreeAt[unitIndex]; }
    public List<OpenBatch> openBatches() { return List.copyOf(openBatches); }

    /** Deep copy, so scheduling one order never mutates the caller's snapshot. */
    StationLoad copy() {
        List<OpenBatch> b = new ArrayList<>();
        for (OpenBatch ob : openBatches) b.add(ob.copy());
        return new StationLoad(stationId, unitFreeAt, b);
    }

    int earliestUnit() {
        int best = 0;
        for (int i = 1; i < unitFreeAt.length; i++) {
            if (unitFreeAt[i].isBefore(unitFreeAt[best])) best = i;
        }
        return best;
    }

    void occupy(int unitIndex, LocalDateTime until) {
        if (until.isAfter(unitFreeAt[unitIndex])) unitFreeAt[unitIndex] = until;
    }

    List<OpenBatch> mutableBatches() { return openBatches; }
}
