package com.foodnova.scheduler;

/** One cart line with the kitchen facts needed to schedule it. */
public record CartLine(long menuItemId, long stationId, int prepMin, int batchSize, int qty) {
    public CartLine {
        if (qty <= 0) throw new IllegalArgumentException("qty must be positive");
        if (prepMin <= 0 || batchSize <= 0) throw new IllegalArgumentException("prep time and batch size must be positive");
    }
}
