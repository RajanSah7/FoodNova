package com.foodnova.scheduler;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Result of scheduling one order. readyAt = latest item finish + buffer.
 * updatedLoads is the station state after this order, for chaining.
 */
public record SchedulePlan(List<LinePlan> lines, LocalDateTime lastFinishAt, LocalDateTime readyAt,
                           Map<Long, StationLoad> updatedLoads) {
}
