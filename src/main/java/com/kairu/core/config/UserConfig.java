package com.kairu.core.config;

import java.nio.file.Path;
import java.time.ZoneId;

import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.time.PomodoroConfig;

public record UserConfig(
        int dailyGoal,
        String timezone,
        int focusMinutes,
        int shortBreakMinutes,
        int focusCountPerCycle,
        int minSessionMinutes,
        String luaDir,
        String dataDir) {

    public static final int DEFAULT_DAILY_GOAL = 3;
    public static final int DEFAULT_FOCUS_MINUTES = 20;
    public static final int DEFAULT_SHORT_BREAK_MINUTES = 5;
    public static final int DEFAULT_FOCUS_COUNT_PER_CYCLE = 4;
    public static final int DEFAULT_MIN_SESSION_MINUTES = 5;

    public static UserConfig defaults(Path configDir) {
        return new UserConfig(
                DEFAULT_DAILY_GOAL,
                ZoneId.systemDefault().getId(),
                DEFAULT_FOCUS_MINUTES,
                DEFAULT_SHORT_BREAK_MINUTES,
                DEFAULT_FOCUS_COUNT_PER_CYCLE,
                DEFAULT_MIN_SESSION_MINUTES,
                configDir.resolve("lua").toString(),
                PersistencePaths.dataDir().toString());
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public PomodoroConfig pomodoroConfig() {
        return new PomodoroConfig(
                java.time.Duration.ofMinutes(focusMinutes),
                java.time.Duration.ofMinutes(shortBreakMinutes),
                focusCountPerCycle);
    }

    public Path luaDirPath() {
        return Path.of(luaDir);
    }

    public Path dataDirPath() {
        return Path.of(dataDir);
    }
}
