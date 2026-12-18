package com.foodnova.scheduler;

import java.time.LocalDateTime;
import java.util.List;

/** Where one cart line cooks. A line larger than a batch spans several allocations. */
public record LinePlan(CartLine line, List<Allocation> allocations) {
    public LocalDateTime startAt() {
        return allocations.stream().map(Allocation::startAt).min(LocalDateTime::compareTo).orElseThrow();
    }

    public LocalDateTime finishAt() {
        return allocations.stream().map(Allocation::finishAt).max(LocalDateTime::compareTo).orElseThrow();
    }
}
