package com.kairu.core.config;

import java.time.ZoneId;

public record UserConfig(
        int dailyGoal,
        String timezone,
        int focusMinutes,
        int shortBreakMinutes,
        int focusCountPerCycle) {

    public static final int DEFAULT_DAILY_GOAL = 3;
    public static final int DEFAULT_FOCUS_MINUTES = 20;
    public static final int DEFAULT_SHORT_BREAK_MINUTES = 5;
    public static final int DEFAULT_FOCUS_COUNT_PER_CYCLE = 4;

    public static UserConfig defaults() {
        return new UserConfig(
                DEFAULT_DAILY_GOAL,
                ZoneId.systemDefault().getId(),
                DEFAULT_FOCUS_MINUTES,
                DEFAULT_SHORT_BREAK_MINUTES,
                DEFAULT_FOCUS_COUNT_PER_CYCLE);
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }
}
