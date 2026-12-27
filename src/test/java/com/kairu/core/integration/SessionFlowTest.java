package com.kairu.core.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.kairu.core.bus.EventListener;
import com.kairu.core.bus.SimpleEventBus;
import com.kairu.core.event.SessionCompletedEvent;
import com.kairu.core.event.TimerCancelEvent;
import com.kairu.core.event.TimerPausedEvent;
import com.kairu.core.event.TimerResumeEvent;
import com.kairu.core.event.TimerStartedEvent;
import com.kairu.core.event.TimerStoppedEvent;
import com.kairu.core.session.InMemorySessionRepository;
import com.kairu.core.session.Session;
import com.kairu.core.session.SessionCompletedPersistenceListener;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.SessionRuntime;
import com.kairu.core.session.Tag;
import com.kairu.core.time.ManualClock;
import com.kairu.core.time.PausableTimer;
import com.kairu.core.time.Timer;
import com.kairu.core.time.TimerFactory;
import com.kairu.core.time.sessionTimer;

public class SessionFlowTest{


    private SimpleEventBus bus;
    private ManualClock clock;
    private SessionRuntime runtime;
    private UUID id1;  
    private Tag tag;
    private Timer timer;
    private TimerFactory factory;

  @BeforeEach
  void setup() {
    this.bus = new SimpleEventBus();
    this.clock = new ManualClock(Instant.now(), ZoneId.systemDefault());
    this.id1 = UUID.randomUUID();
    this.tag = new Tag("test");
    this.factory = new TimerFactory(clock, bus);
    this.timer = factory.createDefaultTimer(id1);
    this.runtime = new SessionRuntime(id1, bus, clock, tag,timer);
  } 

  private void startSession() {
    runtime.onEvent(new TimerStartedEvent(clock.now(),id1));
    clock.advanceSeconds(10);
  }

  @Test
  public void basicSessionflow(){
    
    SessionRepository repository = new InMemorySessionRepository();
    EventListener<SessionCompletedEvent> listener = new SessionCompletedPersistenceListener(repository); 
    sessionTimer timer = new sessionTimer(clock, bus, id1);

    bus.subscribeListener(SessionCompletedEvent.class, listener);
    bus.subscribeListener(TimerStartedEvent.class, runtime );
    bus.subscribeListener(TimerStoppedEvent.class, runtime );
    bus.subscribeListener(TimerResumeEvent.class, runtime );
    bus.subscribeListener(TimerPausedEvent.class, runtime );
    bus.subscribeListener(TimerCancelEvent.class, runtime );
    
    timer.start();
    clock.advanceSeconds(600);
    timer.pause();
    clock.advanceSeconds(300);
    timer.resume();
    clock.advanceSeconds(600);
    timer.stop();

    assertEquals(1, repository.findAll().size());
    assertEquals(20, repository.findById(id1).get().getTotalDuration().toMinutes());
    assertEquals(2, repository.findById(id1).get().getIntervals().size());


  }

  @Test
  public void StopAfterPauseGiveOneInterval(){

    Timer timer = new sessionTimer(clock, bus,id1);
    SessionRepository repository = new InMemorySessionRepository();
    EventListener<SessionCompletedEvent> listener = new SessionCompletedPersistenceListener(repository); 

    bus.subscribeListener(SessionCompletedEvent.class, listener);
    bus.subscribeListener(TimerStartedEvent.class, runtime );
    bus.subscribeListener(TimerStoppedEvent.class, runtime );
    bus.subscribeListener(TimerResumeEvent.class, runtime );
    bus.subscribeListener(TimerPausedEvent.class, runtime );
    
    timer.start();
    clock.advanceSeconds(1000);
    if (timer instanceof PausableTimer pt) {
      pt.pause();
    }
    timer.stop();
    
    assertEquals(1, repository.findAll().getFirst().getIntervals().size());

    
  }

  @Test
  void idleState_ShouldOnlyAllowStart() {
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerStoppedEvent(clock.now(),id1)));
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerPausedEvent(clock.now(),id1)));
        
    assertDoesNotThrow(() -> runtime.onEvent(new TimerStartedEvent(clock.now(),id1)));
  }

  @Test
  void runningState_ShouldNotAllowDuplicateStart() {
    startSession(); // Helper para ir ao estado Running
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerStartedEvent(clock.now(),id1)));
    assertDoesNotThrow(() -> runtime.onEvent(new TimerPausedEvent(clock.now(),id1)));
  }

  @Test
  void pausedState_ShouldOnlyAllowResume() {
    startSession();
    runtime.onEvent(new TimerPausedEvent(clock.now(),id1)); // Indo para Paused

    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerStartedEvent(clock.now(),id1)));
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerPausedEvent(clock.now(),id1)));
        
    assertDoesNotThrow(() -> runtime.onEvent(new TimerResumeEvent(clock.now(),id1)));
  }

  @Test
  void stoppedState_ShouldLockRuntime() {
    startSession();
    clock.advanceSeconds(1000);
    runtime.onEvent(new TimerStoppedEvent(clock.now(),id1)); // Finalizando
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerStartedEvent(clock.now(),id1)));
    assertThrows(IllegalStateException.class, () -> runtime.onEvent(new TimerResumeEvent(clock.now(),id1)));
        
    Session session = runtime.finishSession();
    assertNotNull(session);
  }

  @Test
  void cancelFlow_ImmediatelyAfterStart_ShouldNotPersist() {
    SessionRepository repository = new InMemorySessionRepository();
    EventListener<SessionCompletedEvent> listener = new SessionCompletedPersistenceListener(repository);
    sessionTimer timer = new sessionTimer(clock, bus, id1);

    bus.subscribeListener(SessionCompletedEvent.class, listener);
    bus.subscribeListener(TimerStartedEvent.class, runtime);
    bus.subscribeListener(TimerStoppedEvent.class, runtime);
    bus.subscribeListener(TimerResumeEvent.class, runtime);
    bus.subscribeListener(TimerPausedEvent.class, runtime);
    bus.subscribeListener(TimerCancelEvent.class, runtime);

    timer.start();
    clock.advanceSeconds(600);
    timer.cancel();

    assertEquals(0, repository.findAll().size());
    assertEquals(Timer.State.IDLE, timer.getState());
    assertEquals(0, runtime.getDuration().toSeconds());
  }

  @Test
  void cancelAfterPauseResume_ShouldNotPersist() {
    SessionRepository repository = new InMemorySessionRepository();
    EventListener<SessionCompletedEvent> listener = new SessionCompletedPersistenceListener(repository);
    sessionTimer timer = new sessionTimer(clock, bus, id1);

    bus.subscribeListener(SessionCompletedEvent.class, listener);
    bus.subscribeListener(TimerStartedEvent.class, runtime);
    bus.subscribeListener(TimerStoppedEvent.class, runtime);
    bus.subscribeListener(TimerResumeEvent.class, runtime);
    bus.subscribeListener(TimerPausedEvent.class, runtime);
    bus.subscribeListener(TimerCancelEvent.class, runtime);

    timer.start();
    clock.advanceSeconds(600);
    timer.pause();
    clock.advanceSeconds(300);
    timer.resume();
    clock.advanceSeconds(600);
    timer.cancel();

    assertEquals(0, repository.findAll().size());
    assertThrows(IllegalStateException.class, () -> runtime.finishSession());
  }

  @Test
  void cancelTimer_ShouldNotPublishSessionCompleted() {
    AtomicReference<SessionCompletedEvent> completedRef = new AtomicReference<>();
    sessionTimer timer = new sessionTimer(clock, bus, id1);

    bus.subscribeListener(SessionCompletedEvent.class, completedRef::set);
    bus.subscribeListener(TimerStartedEvent.class, runtime);
    bus.subscribeListener(TimerStoppedEvent.class, runtime);
    bus.subscribeListener(TimerResumeEvent.class, runtime);
    bus.subscribeListener(TimerPausedEvent.class, runtime);
    bus.subscribeListener(TimerCancelEvent.class, runtime);

    timer.start();
    clock.advanceSeconds(600);
    timer.cancel();

    assertNull(completedRef.get());
  }
}
