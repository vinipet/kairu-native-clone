package com.kairu.core.Bootstrap;

import com.kairu.core.Statistics.SessionStatsService;
import com.kairu.core.Statistics.TagQuotaService;
import com.kairu.core.bus.EventBus;
import com.kairu.core.bus.SimpleEventBus;
import com.kairu.core.event.SessionCompletedEvent;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.session.SessionCompletedPersistenceListener;
import com.kairu.core.session.SessionManager;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.TagRepository;
import com.kairu.core.time.Clock;

public class Bootstrap{
  
  public static ApplicationContext createFileContext(Clock clock){
    EventBus bus = new SimpleEventBus();
    SessionRepository repository =  PersistenceModule.initializeFileSessionPersistence(PersistencePaths.sessionsFile());
    SessionManager manager = CoreModule.createCore(bus, clock);
    TagRepository tagRepository = PersistenceModule.initializeFileTagPersistence(PersistencePaths.tagFile());
    SessionStatsService analytics = new SessionStatsService(repository, clock);

    bus.subscribeListener(SessionCompletedEvent.class, new SessionCompletedPersistenceListener(repository));

    TagQuotaService quotas = new TagQuotaService(tagRepository, repository, clock);

    return new ApplicationContext(bus, repository, manager, tagRepository, analytics, quotas);
  }


  public static ApplicationContext createInMemoryContext(Clock clock){
    EventBus bus = new SimpleEventBus();
    SessionRepository repository =  PersistenceModule.initializeInMemorySessionPercistence();
    SessionManager manager = CoreModule.createCore(bus, clock);
    TagRepository tagRepository = PersistenceModule.initializeInMemoryTagPersistence();
    SessionStatsService analytics = new SessionStatsService(repository, clock );

    bus.subscribeListener(SessionCompletedEvent.class, new SessionCompletedPersistenceListener(repository));

    TagQuotaService quotas = new TagQuotaService(tagRepository, repository, clock);

    return new ApplicationContext(bus, repository, manager, tagRepository, analytics, quotas);
  }
}
