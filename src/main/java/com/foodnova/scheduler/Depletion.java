package com.foodnova.scheduler;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Sell-out countdown. Rate = portions sold in the recent window / window minutes.
 * The alert fires while stock is still above zero: when the projected sell-out
 * is within alertMin, or falls before service ends.
 */
public final class Depletion {
    public enum Level { OK, WARN, ALERT, SOLD_OUT }

    public record Result(double perMinute, Integer minutesLeft, LocalDateTime sellOutAt, Level level) {}

    private Depletion() {}

    public static Result compute(int stockLeft, int soldInWindow, int windowMin, LocalDateTime now,
                                 LocalDateTime serviceEnd, int alertMin) {
        if (stockLeft <= 0) return new Result(0, 0, now, Level.SOLD_OUT);
        double rate = windowMin <= 0 ? 0 : (double) soldInWindow / windowMin;
        if (rate <= 0) return new Result(0, null, null, Level.OK);
        int minutes = (int) Math.floor(stockLeft / rate);
        LocalDateTime at = now.plusMinutes(minutes);
        boolean beforeClose = serviceEnd != null && at.isBefore(serviceEnd);
        Level level = minutes <= alertMin ? Level.ALERT
                : beforeClose ? Level.WARN : Level.OK;
        if (level == Level.WARN && Duration.between(now, at).toMinutes() <= alertMin * 2L) level = Level.ALERT;
        return new Result(rate, minutes, at, level);
    }
}
