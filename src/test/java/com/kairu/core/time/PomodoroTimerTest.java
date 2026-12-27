package com.kairu.core.time;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Bootstrap.Bootstrap;
import com.kairu.core.bus.SimpleEventBus;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.commands.builtin.StartCommand;
import com.kairu.core.event.SessionCompletedEvent;
import com.kairu.core.event.TimerCancelEvent;
import com.kairu.core.event.TimerPausedEvent;
import com.kairu.core.event.TimerResumeEvent;
import com.kairu.core.event.TimerStartedEvent;
import com.kairu.core.event.TimerStoppedEvent;
import com.kairu.core.session.InMemorySessionRepository;
import com.kairu.core.session.SessionCompletedPersistenceListener;
import com.kairu.core.session.SessionManager;
import com.kairu.core.session.Tag;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PomodoroTimerTest {

    private SimpleEventBus bus;
    private ManualClock clock;
    private TimerFactory factory;
    private SessionManager manager;
    private InMemorySessionRepository repository;
    private Tag tag;

    private final List<TimerStartedEvent> started = new ArrayList<>();
    private final List<TimerPausedEvent> paused = new ArrayList<>();
    private final List<TimerResumeEvent> resumed = new ArrayList<>();
    private final List<TimerStoppedEvent> stopped = new ArrayList<>();
    private final List<TimerCancelEvent> cancelled = new ArrayList<>();
    private final List<SessionCompletedEvent> completed = new ArrayList<>();

    @BeforeEach
    void setup() {
        bus = new SimpleEventBus();
        clock = new ManualClock(Instant.now(), ZoneId.systemDefault());
        factory = new TimerFactory(clock, bus);
        manager = new SessionManager(bus, clock, factory);
        repository = new InMemorySessionRepository();
        tag = new Tag("test");

        bus.subscribeListener(SessionCompletedEvent.class, new SessionCompletedPersistenceListener(repository));
        bus.subscribeListener(TimerStartedEvent.class, started::add);
        bus.subscribeListener(TimerPausedEvent.class, paused::add);
        bus.subscribeListener(TimerResumeEvent.class, resumed::add);
        bus.subscribeListener(TimerStoppedEvent.class, stopped::add);
        bus.subscribeListener(TimerCancelEvent.class, cancelled::add);
        bus.subscribeListener(SessionCompletedEvent.class, completed::add);
    }

    @Test
    void fullCycle_focusAndShortBreak_noBreakAfterLastFocus() {
        manager.startPomodoroSession(tag, new PomodoroConfig(Duration.ofMinutes(20), Duration.ofMinutes(5), 4));
        PomodoroTimer timer = (PomodoroTimer) manager.getTimer();

        assertEquals(Timer.State.RUNNING, timer.getState());
        assertEquals(1, started.size());
        assertEquals(0, timer.getFocusCount());

        for (int k = 1; k <= 3; k++) {
            clock.advanceSeconds(19 * 60 + 59);
            assertEquals(PomodoroTimer.TickResult.NONE, timer.tick());

            clock.advanceSeconds(1);
            assertEquals(PomodoroTimer.TickResult.TRANSITIONED, timer.tick());
            assertEquals(Timer.State.PAUSED, timer.getState());
            assertEquals(k, timer.getFocusCount());
            assertEquals(k, paused.size());
            assertTrue(timer.isBreakWindowActive());

            clock.advanceSeconds(4 * 60 + 59);
            assertEquals(PomodoroTimer.TickResult.NONE, timer.tick());
            assertFalse(timer.isBreakWindowActive());

            clock.advanceSeconds(1);
            assertEquals(PomodoroTimer.TickResult.TRANSITIONED, timer.tick());
            assertEquals(Timer.State.RUNNING, timer.getState());
            assertEquals(k, resumed.size());
            assertFalse(timer.isBreakWindowActive());
        }

        clock.advanceSeconds(20 * 60);
        assertEquals(PomodoroTimer.TickResult.CYCLE_COMPLETE, timer.tick());
        assertEquals(4, timer.getFocusCount());
        assertEquals(3, paused.size());
        assertEquals(3, resumed.size());
        assertEquals(1, stopped.size());
        assertEquals(Timer.State.RUNNING, timer.getState(), "Timer ainda RUNNING na transição W1");

        assertEquals(StopResult.SUCCESS, manager.stopSession());
        assertEquals(Timer.State.STOPPED, timer.getState());
        assertEquals(1, stopped.size(), "stop() nao deve duplicar TimerStoppedEvent");
        assertNull(manager.getCurrentRuntime());
        assertEquals(1, completed.size());
        assertEquals(1, repository.findAll().size());

        var session = repository.findAll().getFirst();
        assertEquals(4, session.getIntervals().size());
        assertEquals(Duration.ofMinutes(80), session.getTotalDuration());
        assertEquals(PomodoroTimer.TickResult.NONE, timer.tick());
    }

    @Test
    void singleFocusCycle_N1_hasZeroBreaks() {
        manager.startPomodoroSession(tag, new PomodoroConfig(Duration.ofMinutes(20), Duration.ofMinutes(5), 1));
        PomodoroTimer timer = (PomodoroTimer) manager.getTimer();

        clock.advanceSeconds(20 * 60);
        assertEquals(PomodoroTimer.TickResult.CYCLE_COMPLETE, timer.tick());
        assertEquals(1, timer.getFocusCount());
        assertEquals(0, paused.size());
        assertEquals(0, resumed.size());
        assertEquals(1, stopped.size());
        assertEquals(Timer.State.RUNNING, timer.getState());

        assertEquals(StopResult.SUCCESS, manager.stopSession());
        assertEquals(Timer.State.STOPPED, timer.getState());
        assertEquals(1, stopped.size());
        assertEquals(1, repository.findAll().size());
        assertEquals(1, repository.findAll().getFirst().getIntervals().size());
        assertEquals(Duration.ofMinutes(20), repository.findAll().getFirst().getTotalDuration());
    }

    @Test
    void breakWindow_onlyFirstFiveSecondsOfBreak() {
        manager.startPomodoroSession(tag, new PomodoroConfig(Duration.ofMinutes(1), Duration.ofMinutes(1), 3));
        PomodoroTimer timer = (PomodoroTimer) manager.getTimer();

        assertFalse(timer.isBreakWindowActive());

        clock.advanceSeconds(60);
        assertEquals(PomodoroTimer.TickResult.TRANSITIONED, timer.tick());
        assertEquals(Timer.State.PAUSED, timer.getState());
        assertTrue(timer.isBreakWindowActive());

        clock.advanceSeconds(4);
        assertTrue(timer.isBreakWindowActive());

        clock.advanceSeconds(1);
        assertFalse(timer.isBreakWindowActive());

        clock.advanceSeconds(55);
        assertEquals(PomodoroTimer.TickResult.TRANSITIONED, timer.tick());
        assertEquals(Timer.State.RUNNING, timer.getState());
        assertFalse(timer.isBreakWindowActive());
    }

    @Test
    void stopGate_usesDurationCompareTo_atFiveMinuteBoundary() {
        manager.startPomodoroSession(tag, new PomodoroConfig(Duration.ofMinutes(20), Duration.ofMinutes(5), 4));

        clock.advanceSeconds(4 * 60 + 59);
        assertEquals(StopResult.TOO_SHORT, manager.stopSession());

        clock.advanceSeconds(1);
        assertEquals(StopResult.TOO_SHORT, manager.stopSession(), "5:00 exato continua <= 5min");

        clock.advanceSeconds(59);
        assertEquals(StopResult.SUCCESS, manager.stopSession(), "5:59 e > 5min (corrige truncamento toMinutes)");
        assertNull(manager.getCurrentRuntime());
        assertEquals(1, completed.size());
    }

    @Test
    void pauseAndResume_areIgnoredForPomodoro() {
        manager.startPomodoroSession(tag);
        assertDoesNotThrow(() -> {
            manager.pauseSession();
            manager.resumeSession();
        });
        assertEquals(Timer.State.RUNNING, manager.getTimer().getState());
        assertEquals(0, paused.size());
        assertEquals(0, resumed.size());
    }

    @Test
    void cancel_cleansUpAndDoesNotPersist() {
        manager.startPomodoroSession(tag);
        clock.advanceSeconds(600);
        manager.cancelSession();

        assertNull(manager.getCurrentRuntime());
        assertNull(manager.getTimer());
        assertEquals(1, cancelled.size());
        assertEquals(0, completed.size());
        assertEquals(0, repository.findAll().size());
    }

    @Test
    void start_twice_throwsAndConfigRejectsNonPositiveCycle() {
        manager.startPomodoroSession(tag);
        assertThrows(IllegalStateException.class, () -> manager.getTimer().start());

        assertThrows(IllegalArgumentException.class, () -> new PomodoroConfig(null, null, 0));
        assertEquals("focusCountPerCycle deve ser maior que 0",
                assertThrows(IllegalArgumentException.class, () -> new PomodoroConfig(null, null, -1)).getMessage());
    }

    @Test
    void startCommand_pomodoroReturnsModeMarker() {
        ApplicationContext context = Bootstrap.createInMemoryContext(clock);
        context.getTagRepository().save(tag);

        CommandResult<?> result = new StartCommand(context, new Scanner("test\npomodoro\n")).execute(new String[]{});
        assertTrue(result.isSuccess());
        assertEquals("pomodoro-mode", result.getData().orElse(null));
        assertInstanceOf(PomodoroTimer.class, context.getManager().getTimer());

        context.getManager().cancelSession();
        CommandResult<?> classic = new StartCommand(context, new Scanner("test\nclassic\n")).execute(new String[]{});
        assertTrue(classic.isSuccess());
        assertEquals("Sessao iniciada com tag: test", classic.getData().orElse(null));
        assertInstanceOf(sessionTimer.class, context.getManager().getTimer());
    }
}
