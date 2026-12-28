package com.kairu.core.app;

import java.time.Duration;
import java.util.UUID;

public record SessionSnapshot(
        UUID sessionId,
        String tag,
        Duration duration,
        boolean running,
        boolean paused,
        boolean pomodoro) {
}
