package com.kairu.core.session;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import com.kairu.core.event.*;
import com.kairu.core.bus.EventBus;
import com.kairu.core.bus.EventListener;
import com.kairu.core.time.Clock;
import com.kairu.core.time.Interval;
import com.kairu.core.time.Timer;

public class SessionRuntime implements EventListener<Event>{
  
  private final Map<Class<? extends Event>, Consumer<Event>> handlers = new HashMap<>();
  private UUID sessionId;
  private Tag tag;
  private Instant currentStart;
  private List<Interval> intervals = new ArrayList<>();
  private State state = State.IDLE;
  private EventBus bus;
  private Clock clock;
  private Timer timer;
  private enum State{
    IDLE,
    RUNNING,
    PAUSED,
    STOPPED,
    CANCELLED
  };
  
  public Duration getDuration(){
    Duration passDuration = intervals.stream().map(Interval::getDuration).reduce(Duration.ZERO, Duration::plus);

    if (currentStart != null){
      Duration currentIntervalDuration = Duration.between(currentStart, clock.now());
      return passDuration.plus(currentIntervalDuration);
    }
    return passDuration;
  }

  public SessionRuntime(UUID sessionIdParam, EventBus bus, Clock clock, Tag tag, Timer timer){
    this.sessionId = sessionIdParam;
    this.bus = bus;
    this.clock = clock;
    this.tag = tag;
    this.timer = timer;

    handlers.put(TimerStartedEvent.class, e -> this.handleStart((TimerStartedEvent) e));
    handlers.put(TimerStoppedEvent.class, e -> this.handleStop((TimerStoppedEvent) e));
    handlers.put(TimerPausedEvent.class, e -> this.handlePaused((TimerPausedEvent) e));
    handlers.put(TimerResumeEvent.class, e -> this.handleResume((TimerResumeEvent) e));
    handlers.put(TimerCancelEvent.class, e -> this.handleCancel((TimerCancelEvent)e));

  }


  @Override
  public void onEvent(Event event) {
    
    if(event instanceof SessionEvent){
      SessionEvent sessionEvent = (SessionEvent) event;
      if(!sessionEvent.getSessionId().equals(sessionId)){
        throw new IllegalStateException("the id of event not is the same of session id");
      }
    }

    Consumer<Event> handler = handlers.get(event.getClass());

    if (handler != null){
      handler.accept(event);
    }

  }
  
  private void handleStart(TimerStartedEvent e){
    if (state != State.IDLE){
      throw new IllegalStateException("cant start a session who is started");
    } 
    currentStart = e.getOccurredAt();
    state = State.RUNNING;
  }

  private void handleStop(TimerStoppedEvent e){
    if (state != State.RUNNING && state != State.PAUSED){
      throw new IllegalStateException("cant stop a stopped session");
    }
    
    if(state == State.RUNNING){
      Interval currentInterval = new Interval(currentStart, e.getOccurredAt());
      if (currentInterval.getDuration().isNegative() || currentInterval.getDuration().isZero()){
        throw new IllegalArgumentException("the interval must be positive ");
      }
      intervals.add(currentInterval);
    }

    currentStart = null;
    state = State.STOPPED;
    Session session = finishSession();
    bus.publishEvent(new SessionCompletedEvent(clock.now(), sessionId ,session));

  }

  private void handlePaused(TimerPausedEvent e){
    if(state != State.RUNNING){
      throw new IllegalStateException("cant pause a session who arent running.");
    }
    
    intervals.add(new Interval(currentStart, e.getOccurredAt()));
    currentStart = null;
    state = State.PAUSED;

  }

  private void handleResume(TimerResumeEvent e){
    if(state != State.PAUSED){
      throw new IllegalStateException("cant resume a session who arent paused.");
    }
    currentStart = e.getOccurredAt();
    state = State.RUNNING;

  }

  private void handleCancel(TimerCancelEvent e){
    currentStart = null;
    intervals.clear();
    state = State.CANCELLED; 
  }

  public Session finishSession(){
    if(state == State.CANCELLED){
      throw new IllegalStateException("cant finish a cancelled session");
    }
    Session session = new Session(sessionId, intervals, tag);
    return session;
  }

  public Instant getCurrentStart(){
    return currentStart;
  }

  public UUID getSessionId() {
      return sessionId;
  }

  public boolean isRunning() {
      return state == State.RUNNING;
  }

  public boolean isPaused() {
      return state == State.PAUSED;
  }

  public Timer getTimer() {
      return timer;
  }

  public Tag getTag() {
      return tag;
  }
}
