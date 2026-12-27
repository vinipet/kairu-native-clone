package com.kairu.core.time;

import java.time.Duration;

public class PomodoroConfig {
    private final Duration focusDuration;
    private final Duration shortBreakDuration;
    private final int focusCountPerCycle;

    public PomodoroConfig(Duration focusDuration, Duration shortBreakDuration, int focusCountPerCycle) {
        this.focusDuration = focusDuration == null ? Duration.ofMinutes(20) : focusDuration;
        this.shortBreakDuration = shortBreakDuration == null ? Duration.ofMinutes(5) : shortBreakDuration;
        if (focusCountPerCycle <= 0) {
            throw new IllegalArgumentException("focusCountPerCycle deve ser maior que 0");
        }
        this.focusCountPerCycle = focusCountPerCycle;
    }

    public PomodoroConfig() {
        this(Duration.ofMinutes(20), Duration.ofMinutes(5), 4);
    }

    public Duration getFocusDuration() {
        return focusDuration;
    }

    public Duration getShortBreakDuration() {
        return shortBreakDuration;
    }

    public int getFocusCountPerCycle() {
        return focusCountPerCycle;
    }
}
