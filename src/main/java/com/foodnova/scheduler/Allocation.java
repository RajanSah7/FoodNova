package com.foodnova.scheduler;

import java.time.LocalDateTime;

/**
 * A share of a cart line placed in a batch.
 * joined = true: an existing batch (batchId set, or a batch created earlier in this run).
 * joined = false: a new batch opened by this allocation.
 */
public record Allocation(long menuItemId, long stationId, int unitIndex, Long existingBatchId, boolean joined,
                         LocalDateTime startAt, LocalDateTime finishAt, int qty, int batchCapacity) {
}
