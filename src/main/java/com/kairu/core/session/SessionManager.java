package com.kairu.core.session;

import java.time.Duration;
import java.util.UUID;

import com.kairu.core.bus.EventBus;
import com.kairu.core.event.TimerCancelEvent;
import com.kairu.core.event.TimerPausedEvent;
import com.kairu.core.event.TimerResumeEvent;
import com.kairu.core.event.TimerStartedEvent;
import com.kairu.core.event.TimerStoppedEvent;
import com.kairu.core.time.Clock;
import com.kairu.core.time.PausableTimer;
import com.kairu.core.time.PomodoroConfig;
import com.kairu.core.time.PomodoroTimer;
import com.kairu.core.time.StopResult;
import com.kairu.core.time.Timer;
import com.kairu.core.time.TimerFactory;

public class SessionManager {

  private final EventBus bus;
  private final Clock clock;
  private final TimerFactory factory;
  private final PomodoroConfig defaultPomodoroConfig;
  private final Duration minSessionDuration;
  private SessionRuntime currentRuntime;

  public SessionManager(EventBus bus, Clock clock, TimerFactory factory) {
    this(bus, clock, factory, new PomodoroConfig(), Duration.ofMinutes(5));
  }

  public SessionManager(EventBus bus, Clock clock, TimerFactory factory, PomodoroConfig defaultPomodoroConfig) {
    this(bus, clock, factory, defaultPomodoroConfig, Duration.ofMinutes(5));
  }

  public SessionManager(EventBus bus, Clock clock, TimerFactory factory, PomodoroConfig defaultPomodoroConfig, Duration minSessionDuration) {
    this.bus = bus;
    this.clock = clock;
    this.factory = factory;
    this.defaultPomodoroConfig = defaultPomodoroConfig == null ? new PomodoroConfig() : defaultPomodoroConfig;
    this.minSessionDuration = (minSessionDuration == null || minSessionDuration.isNegative() || minSessionDuration.isZero())
        ? Duration.ofMinutes(5)
        : minSessionDuration;
  }

  public void startSession(Tag tag) {
    if (currentRuntime != null) {
      throw new IllegalStateException("there is already an active session");
    }
    UUID id = UUID.randomUUID();
    attachRuntime(id, tag, factory.createDefaultTimer(id));
  }

  public void startPomodoroSession(Tag tag) {
    startPomodoroSession(tag, defaultPomodoroConfig);
  }

  public void startPomodoroSession(Tag tag, PomodoroConfig config) {
    if (currentRuntime != null) {
      throw new IllegalStateException("there is already an active session");
    }
    UUID id = UUID.randomUUID();
    attachRuntime(id, tag, factory.createPomodoroTimer(id, config));
  }

  private void attachRuntime(UUID id, Tag tag, Timer timer) {
    currentRuntime = new SessionRuntime(id, bus, clock, tag, timer);
    bus.subscribeListener(TimerStartedEvent.class, currentRuntime);
    bus.subscribeListener(TimerPausedEvent.class, currentRuntime);
    bus.subscribeListener(TimerResumeEvent.class, currentRuntime);
    bus.subscribeListener(TimerStoppedEvent.class, currentRuntime);
    bus.subscribeListener(TimerCancelEvent.class, currentRuntime);
    timer.start();
  }

  public void resumeSession() {
    if (currentRuntime == null) {
      throw new IllegalStateException("need a active, and paused session to resume");
    }
    if (currentRuntime.getTimer() instanceof PausableTimer pausableTimer) {
      pausableTimer.resume();
    }
  }

  public void pauseSession() {
    if (currentRuntime == null) {
      throw new IllegalStateException("need a active, and running session to pause");
    }
    if (currentRuntime.getTimer() instanceof PausableTimer pausableTimer) {
      pausableTimer.pause();
    }
  }

  public StopResult stopSession() {
    if (currentRuntime == null) {
      throw new IllegalStateException("need a active session to stop");
    }

    Duration duration = currentRuntime.getDuration();

    if (duration.compareTo(minSessionDuration) <= 0) {
      return StopResult.TOO_SHORT;
    }
    currentRuntime.getTimer().stop();
    bus.unsubscribeForAll(currentRuntime);
    currentRuntime = null;
    return StopResult.SUCCESS;
  }

  public void cancelSession() {
    currentRuntime.getTimer().cancel();
    bus.unsubscribeForAll(currentRuntime);
    currentRuntime = null;
  }

  public SessionRuntime getCurrentRuntime() {
    return currentRuntime;
  }

  public Timer getTimer() {
    if (currentRuntime == null) {
      return null;
    }
    return currentRuntime.getTimer();
  }
}
