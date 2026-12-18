package com.foodnova.scheduler;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static com.foodnova.scheduler.ReadyTimePolicy.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class ReadyTimePolicyTest {
    static final LocalDateTime SHOWN = LocalDateTime.of(2026, 12, 18, 12, 57);

    @Test
    void earlierEstimateMovesDisplayEarlier() {
        var d = ReadyTimePolicy.apply(SHOWN, SHOWN.minusMinutes(3), 2);
        assertEquals(SHOWN.minusMinutes(3), d.displayed());
        assertEquals(EARLIER, d.outcome());
    }

    @Test
    void laterEstimateWithinBufferIsKeptInternallyNotShown() {
        var d = ReadyTimePolicy.apply(SHOWN, SHOWN.plusMinutes(2), 2);
        assertEquals(SHOWN, d.displayed(), "display never moves later");
        assertEquals(SHOWN.plusMinutes(2), d.estimated());
        assertEquals(LATER_ABSORBED_BY_BUFFER, d.outcome());
    }

    @Test
    void laterEstimatePastBufferIsDelayed() {
        var d = ReadyTimePolicy.apply(SHOWN, SHOWN.plusMinutes(3), 2);
        assertEquals(SHOWN, d.displayed());
        assertEquals(DELAYED, d.outcome());
    }

    @Test
    void sameEstimateUnchanged() {
        assertEquals(UNCHANGED, ReadyTimePolicy.apply(SHOWN, SHOWN, 2).outcome());
    }
}
