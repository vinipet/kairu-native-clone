package com.kairu.core.time;

import com.kairu.core.bus.EventBus;
import com.kairu.core.event.TimerCancelEvent;
import com.kairu.core.event.TimerPausedEvent;
import com.kairu.core.event.TimerResumeEvent;
import com.kairu.core.event.TimerStartedEvent;
import com.kairu.core.event.TimerStoppedEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public final class PomodoroTimer implements Timer {

    public enum TickResult {
        NONE,
        TRANSITIONED,
        CYCLE_COMPLETE
    }

    public static final Duration BREAK_STOP_WINDOW = Duration.ofSeconds(5);

    private State state = Timer.State.IDLE;
    private final Clock clock;
    private final EventBus bus;
    private final UUID id;
    private final PomodoroConfig config;

    private Instant phaseStart;
    private int focusCount = 0;
    private boolean cycleComplete = false;

    public PomodoroTimer(Clock clock, EventBus bus, UUID id, PomodoroConfig config) {
        this.clock = clock;
        this.bus = bus;
        this.id = id;
        this.config = config == null ? new PomodoroConfig() : config;
    }

    public PomodoroTimer(Clock clock, EventBus bus, UUID id) {
        this(clock, bus, id, new PomodoroConfig());
    }

    @Override
    public void start() {
        if (Timer.State.IDLE != state) {
            throw new IllegalStateException("nao pode começar uma sessão antes de terminar outra");
        }
        state = Timer.State.RUNNING;
        phaseStart = clock.now();
        focusCount = 0;
        cycleComplete = false;
        bus.publishEvent(new TimerStartedEvent(clock.now(), id));
    }

    @Override
    public void stop() {
        switch (state) {
            case PAUSED, RUNNING -> {
                state = Timer.State.STOPPED;
                if (!cycleComplete) {
                    bus.publishEvent(new TimerStoppedEvent(clock.now(), id));
                }
            }
            case STOPPED -> {
            }
            case IDLE -> throw new IllegalStateException("nao pode finalizar uma sessão nao iniciada");
        }
    }

    @Override
    public void cancel() {
        state = Timer.State.IDLE;
        phaseStart = null;
        cycleComplete = false;
        bus.publishEvent(new TimerCancelEvent(clock.now(), id));
    }

    @Override
    public State getState() {
        return state;
    }

    public PomodoroConfig getConfig() {
        return config;
    }

    public int getFocusCount() {
        return focusCount;
    }

    public Instant getPhaseStart() {
        return phaseStart;
    }

    public boolean isBreakWindowActive() {
        return state == State.PAUSED
                && phaseStart != null
                && Duration.between(phaseStart, clock.now()).compareTo(BREAK_STOP_WINDOW) < 0;
    }

    public TickResult tick() {
        if (state == Timer.State.STOPPED || state == Timer.State.IDLE || cycleComplete || phaseStart == null) {
            return TickResult.NONE;
        }

        Duration elapsed = Duration.between(phaseStart, clock.now());
        if (state == Timer.State.RUNNING) {
            if (elapsed.compareTo(config.getFocusDuration()) < 0) {
                return TickResult.NONE;
            }
            focusCount++;
            if (focusCount == config.getFocusCountPerCycle()) {
                cycleComplete = true;
                bus.publishEvent(new TimerStoppedEvent(clock.now(), id));
                return TickResult.CYCLE_COMPLETE;
            }
            state = Timer.State.PAUSED;
            phaseStart = clock.now();
            bus.publishEvent(new TimerPausedEvent(clock.now(), id));
            return TickResult.TRANSITIONED;
        }

        if (elapsed.compareTo(config.getShortBreakDuration()) < 0) {
            return TickResult.NONE;
        }
        state = Timer.State.RUNNING;
        phaseStart = clock.now();
        bus.publishEvent(new TimerResumeEvent(clock.now(), id));
        return TickResult.TRANSITIONED;
    }
}
