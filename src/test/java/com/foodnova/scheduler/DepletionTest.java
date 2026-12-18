package com.foodnova.scheduler;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Required output #3: the alert fires before the item actually sells out. */
class DepletionTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 12, 30);
    static final LocalDateTime CLOSE = LocalDateTime.of(2026, 12, 18, 14, 0);

    @Test
    void alertFiresWhileStockRemains() {
        // 20 samosas left, 24 sold in the last 30 min -> 0.8/min -> sells out in 25 min (12:55)
        var r = Depletion.compute(20, 24, 30, NOW, CLOSE, 30);
        assertEquals(Depletion.Level.ALERT, r.level());
        assertEquals(25, r.minutesLeft());
        assertEquals(NOW.plusMinutes(25), r.sellOutAt());
        assertTrue(r.sellOutAt().isBefore(CLOSE));
    }

    @Test
    void warnsWhenSellOutFallsBeforeClose() {
        // 60 left at 1/min -> 13:30, before 14:00 close, more than an hour away
        assertEquals(Depletion.Level.WARN, Depletion.compute(70, 30, 30, NOW, CLOSE, 30).level());
    }

    @Test
    void okWhenStockOutlastsService() {
        assertEquals(Depletion.Level.OK, Depletion.compute(200, 15, 30, NOW, CLOSE, 30).level());
        assertEquals(Depletion.Level.OK, Depletion.compute(5, 0, 30, NOW, CLOSE, 30).level(), "nothing selling");
    }

    @Test
    void soldOut() {
        assertEquals(Depletion.Level.SOLD_OUT, Depletion.compute(0, 10, 30, NOW, CLOSE, 30).level());
    }
}
