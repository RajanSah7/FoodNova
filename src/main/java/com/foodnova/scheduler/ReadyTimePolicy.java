package com.foodnova.scheduler;

import java.time.LocalDateTime;

/**
 * Monotone displayed time. The time shown to a customer may move earlier, never later:
 * displayed = min(displayed, newEstimate).
 *
 * A later estimate is kept internally. If even the item-finish time (estimate − buffer)
 * passes the displayed time, the buffer is used up: the order is DELAYED, the
 * customer is told once, and the event goes into the reliability report.
 */
public final class ReadyTimePolicy {

    public enum Outcome { EARLIER, UNCHANGED, LATER_ABSORBED_BY_BUFFER, DELAYED }

    public record Decision(LocalDateTime displayed, LocalDateTime estimated, Outcome outcome) {}

    private ReadyTimePolicy() {}

    /** Scheduling works in whole minutes; "now" is rounded up so nothing starts in the past. */
    public static LocalDateTime ceilMinute(LocalDateTime t) {
        LocalDateTime m = t.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        return m.equals(t) ? m : m.plusMinutes(1);
    }

    public static Decision apply(LocalDateTime displayed, LocalDateTime newEstimate, int bufferMin) {
        if (displayed == null || newEstimate.isBefore(displayed)) {
            return new Decision(newEstimate, newEstimate, displayed == null ? Outcome.UNCHANGED : Outcome.EARLIER);
        }
        if (newEstimate.equals(displayed)) {
            return new Decision(displayed, newEstimate, Outcome.UNCHANGED);
        }
        LocalDateTime itemsDone = newEstimate.minusMinutes(bufferMin);
        Outcome o = itemsDone.isAfter(displayed) ? Outcome.DELAYED : Outcome.LATER_ABSORBED_BY_BUFFER;
        return new Decision(displayed, newEstimate, o);
    }
}
