package com.kairu.core.Bootstrap;

import com.kairu.core.bus.EventBus;
import com.kairu.core.config.UserConfig;
import com.kairu.core.session.SessionManager;
import com.kairu.core.time.Clock;
import com.kairu.core.time.TimerFactory;

public class CoreModule{


  public  static SessionManager createCore(EventBus bus, Clock clock){
    return createCore(bus, clock, UserConfig.defaults(com.kairu.core.persistence.PersistencePaths.configDir()));
  }

  public  static SessionManager createCore(EventBus bus, Clock clock, UserConfig config){
    TimerFactory factory = new TimerFactory(clock, bus);
    SessionManager manager = new SessionManager(bus, clock, factory, config.pomodoroConfig(), java.time.Duration.ofMinutes(config.minSessionMinutes()));
    return manager;
  }
}
