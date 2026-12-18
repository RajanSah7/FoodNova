package com.foodnova.scheduler;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KitchenSchedulerTest {
    static final long GRIDDLE = 1, FRYER = 2, DOSA = 10, SAMOSA = 20, PAROTTA = 30;
    static final LocalDateTime T = LocalDateTime.of(2026, 12, 18, 0, 0);
    final KitchenScheduler scheduler = new KitchenScheduler();

    static LocalDateTime at(int h, int m) { return T.withHour(h).withMinute(m); }

    static CartLine dosa(int qty) { return new CartLine(DOSA, GRIDDLE, 8, 6, qty); }

    @Test
    void identicalItemsFromDifferentOrdersShareOneBatch() {
        Map<Long, StationLoad> loads = Map.of(GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(12, 0)));

        // Three orders of 2 dosas each, same slot: 6 dosas = one batch, 8 minutes, not 24.
        SchedulePlan o1 = scheduler.schedule(List.of(dosa(2)), loads, at(12, 45), at(12, 30), 2);
        SchedulePlan o2 = scheduler.schedule(List.of(dosa(2)), o1.updatedLoads(), at(12, 45), at(12, 31), 2);
        SchedulePlan o3 = scheduler.schedule(List.of(dosa(2)), o2.updatedLoads(), at(12, 45), at(12, 32), 2);

        assertEquals(at(12, 53), o1.lastFinishAt());
        assertEquals(at(12, 53), o2.lastFinishAt());
        assertEquals(at(12, 53), o3.lastFinishAt());
        assertTrue(o2.lines().get(0).allocations().get(0).joined());
        assertTrue(o3.lines().get(0).allocations().get(0).joined());

        StationLoad after = o3.updatedLoads().get(GRIDDLE);
        assertEquals(1, after.openBatches().size());
        assertEquals(6, after.openBatches().get(0).filled());
        assertEquals(at(12, 53), after.unitFreeAt(0), "griddle busy for one batch only");
    }

    @Test
    void fullBatchSpillsIntoNextBatch() {
        Map<Long, StationLoad> loads = Map.of(GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(12, 0)));
        SchedulePlan first = scheduler.schedule(List.of(dosa(5)), loads, at(12, 45), at(12, 30), 2);
        SchedulePlan second = scheduler.schedule(List.of(dosa(3)), first.updatedLoads(), at(12, 45), at(12, 31), 2);

        List<Allocation> a = second.lines().get(0).allocations();
        assertEquals(2, a.size());
        assertEquals(1, a.get(0).qty());
        assertTrue(a.get(0).joined());
        assertEquals(at(12, 53), a.get(0).finishAt());
        assertEquals(2, a.get(1).qty());
        assertFalse(a.get(1).joined());
        assertEquals(at(12, 53), a.get(1).startAt(), "next batch starts when griddle frees");
        assertEquals(at(13, 1), a.get(1).finishAt());
        assertEquals(at(13, 3), second.readyAt());
    }

    @Test
    void largeLineSplitsAcrossBatches() {
        Map<Long, StationLoad> loads = Map.of(GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(12, 0)));
        SchedulePlan p = scheduler.schedule(List.of(dosa(8)), loads, at(12, 45), at(12, 30), 2);
        List<Allocation> a = p.lines().get(0).allocations();
        assertEquals(2, a.size());
        assertEquals(6, a.get(0).qty());
        assertEquals(2, a.get(1).qty());
        assertEquals(at(13, 1), p.lastFinishAt());
    }

    @Test
    void parallelUnitsCookSimultaneously() {
        // Two fryer units: two different fried items start at the same time.
        Map<Long, StationLoad> loads = Map.of(FRYER, StationLoad.freeFrom(FRYER, 2, at(12, 0)));
        SchedulePlan p = scheduler.schedule(List.of(
                new CartLine(SAMOSA, FRYER, 6, 12, 1),
                new CartLine(PAROTTA, FRYER, 7, 6, 1)), loads, at(12, 15), at(12, 5), 2);
        assertEquals(at(12, 15), p.lines().get(0).startAt());
        assertEquals(at(12, 15), p.lines().get(1).startAt());
        assertNotEquals(p.lines().get(0).allocations().get(0).unitIndex(),
                p.lines().get(1).allocations().get(0).unitIndex());
        assertEquals(at(12, 24), p.readyAt());
    }

    @Test
    void singleUnitSerialisesDifferentItems() {
        Map<Long, StationLoad> loads = Map.of(FRYER, StationLoad.freeFrom(FRYER, 1, at(12, 0)));
        SchedulePlan p = scheduler.schedule(List.of(
                new CartLine(SAMOSA, FRYER, 6, 12, 1),
                new CartLine(PAROTTA, FRYER, 7, 6, 1)), loads, at(12, 15), at(12, 5), 2);
        assertEquals(at(12, 21), p.lines().get(1).startAt());
        assertEquals(at(12, 30), p.readyAt());
    }

    @Test
    void neverStartsBeforeNow() {
        // Slot already open, station idle since morning: start is now, not slot start.
        Map<Long, StationLoad> loads = Map.of(GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(9, 0)));
        SchedulePlan p = scheduler.schedule(List.of(dosa(1)), loads, at(12, 45), at(12, 50), 2);
        assertEquals(at(12, 50), p.lines().get(0).startAt());
        assertEquals(at(13, 0), p.readyAt());
    }

    @Test
    void doesNotJoinBatchAlreadyCooking() {
        OpenBatch cooking = new OpenBatch(99L, DOSA, 0, at(12, 40), at(12, 48), 6, 2);
        StationLoad g = new StationLoad(GRIDDLE, new LocalDateTime[]{at(12, 48)}, List.of(cooking));
        SchedulePlan p = scheduler.schedule(List.of(dosa(1)), Map.of(GRIDDLE, g), at(12, 45), at(12, 42), 2);
        Allocation a = p.lines().get(0).allocations().get(0);
        assertFalse(a.joined());
        assertEquals(at(12, 48), a.startAt());
    }

    @Test
    void doesNotJoinBatchFinishingBeforeSlotOpens() {
        OpenBatch early = new OpenBatch(7L, DOSA, 0, at(12, 20), at(12, 28), 6, 1);
        StationLoad g = new StationLoad(GRIDDLE, new LocalDateTime[]{at(12, 28)}, List.of(early));
        SchedulePlan p = scheduler.schedule(List.of(dosa(1)), Map.of(GRIDDLE, g), at(13, 0), at(12, 10), 2);
        assertFalse(p.lines().get(0).allocations().get(0).joined());
        assertEquals(at(13, 0), p.lines().get(0).startAt());
    }

    @Test
    void inputSnapshotIsNotMutated() {
        StationLoad g = StationLoad.freeFrom(GRIDDLE, 1, at(12, 0));
        scheduler.schedule(List.of(dosa(2)), Map.of(GRIDDLE, g), at(12, 45), at(12, 30), 2);
        assertEquals(at(12, 0), g.unitFreeAt(0));
        assertTrue(g.openBatches().isEmpty());
    }

    @Test
    void joinsBatchPlannedToStartWithinGraceMinute() {
        // Slot already running: first order's batch starts 12:50; second order at 12:51 still joins.
        Map<Long, StationLoad> loads = Map.of(GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(9, 0)));
        SchedulePlan o1 = scheduler.schedule(List.of(dosa(2)), loads, at(12, 45), at(12, 50), 2);
        SchedulePlan o2 = scheduler.schedule(List.of(dosa(2)), o1.updatedLoads(), at(12, 45), at(12, 51), 2);
        assertTrue(o2.lines().get(0).allocations().get(0).joined());
        assertEquals(o1.readyAt(), o2.readyAt());
    }
}
