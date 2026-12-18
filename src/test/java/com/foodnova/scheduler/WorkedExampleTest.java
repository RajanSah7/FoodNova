package com.foodnova.scheduler;

import com.foodnova.domain.Canteen;
import com.foodnova.domain.Channel;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The worked example from the brief, verbatim.
 *
 *   Dosa station=griddle prep=8 batch=6 ; Tea station=counter prep=2 batch=10
 *   griddle occupied until 12:47 ; counter free from 12:35
 *   ORDER 2 dosa + 1 tea, placed 12:34, slot 12:45-13:00
 *   EXPECT token A-047, ready 12:57, shelf B
 */
class WorkedExampleTest {
    static final long GRIDDLE = 1, COUNTER = 2, DOSA = 10, TEA = 11;
    static final LocalDateTime T = LocalDateTime.of(2026, 12, 18, 0, 0);

    static LocalDateTime at(int h, int m) { return T.withHour(h).withMinute(m); }

    @Test
    void twoDosaOneTea_readyAt1257_tokenA047_shelfB() {
        Map<Long, StationLoad> loads = Map.of(
                GRIDDLE, StationLoad.freeFrom(GRIDDLE, 1, at(12, 47)),
                COUNTER, StationLoad.freeFrom(COUNTER, 1, at(12, 35)));
        List<CartLine> cart = List.of(
                new CartLine(DOSA, GRIDDLE, 8, 6, 2),
                new CartLine(TEA, COUNTER, 2, 10, 1));

        SchedulePlan plan = new KitchenScheduler().schedule(cart, loads, at(12, 45), at(12, 34), 2);

        LinePlan dosa = plan.lines().get(0);
        LinePlan tea = plan.lines().get(1);

        // Dosa x2: start = max(12:47, 12:45) = 12:47, finish 12:55 — both in ONE batch.
        assertEquals(at(12, 47), dosa.startAt());
        assertEquals(at(12, 55), dosa.finishAt());
        assertEquals(1, dosa.allocations().size(), "2 dosas fit one griddle batch of 6");

        // Tea x1: start = max(12:35, 12:45) = 12:45, finish 12:47.
        assertEquals(at(12, 45), tea.startAt());
        assertEquals(at(12, 47), tea.finishAt());

        // Parallel stations: tea finishes before dosa although ordered together.
        assertTrue(tea.finishAt().isBefore(dosa.finishAt()));

        // Ready = max(12:55, 12:47) + 2 = 12:57.
        assertEquals(at(12, 55), plan.lastFinishAt());
        assertEquals(at(12, 57), plan.readyAt());

        // Token and shelf for the 47th order of the day at canteen A (5 shelves).
        Canteen a = new Canteen();
        a.setCode("A");
        a.setShelfCount(5);
        assertEquals("A-047", Channel.STUDENT.token(a.getCode(), 47));
        assertEquals("B", a.shelfFor(47));
    }
}
