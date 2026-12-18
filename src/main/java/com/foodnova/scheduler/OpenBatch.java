package com.foodnova.scheduler;

import java.time.LocalDateTime;

/**
 * A planned batch that has not started cooking. Identical items from other
 * orders may join it while it has room. batchId is null for a batch created
 * by the current planning run and not yet persisted.
 */
public final class OpenBatch {
    private final Long batchId;
    private final long menuItemId;
    private final int unitIndex;
    private final LocalDateTime startAt;
    private final LocalDateTime finishAt;
    private final int capacity;
    private int filled;

    public OpenBatch(Long batchId, long menuItemId, int unitIndex, LocalDateTime startAt,
                     LocalDateTime finishAt, int capacity, int filled) {
        this.batchId = batchId;
        this.menuItemId = menuItemId;
        this.unitIndex = unitIndex;
        this.startAt = startAt;
        this.finishAt = finishAt;
        this.capacity = capacity;
        this.filled = filled;
    }

    public Long batchId() { return batchId; }
    public long menuItemId() { return menuItemId; }
    public int unitIndex() { return unitIndex; }
    public LocalDateTime startAt() { return startAt; }
    public LocalDateTime finishAt() { return finishAt; }
    public int capacity() { return capacity; }
    public int filled() { return filled; }
    public int room() { return capacity - filled; }

    void add(int qty) { filled += qty; }

    OpenBatch copy() {
        return new OpenBatch(batchId, menuItemId, unitIndex, startAt, finishAt, capacity, filled);
    }
}
