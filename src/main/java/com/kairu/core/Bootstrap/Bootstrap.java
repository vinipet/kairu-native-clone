package com.kairu.core.Bootstrap;

import java.nio.file.Path;

import com.kairu.core.Statistics.SessionStatsService;
import com.kairu.core.Statistics.TagQuotaService;
import com.kairu.core.app.KairuApp;
import com.kairu.core.bus.EventBus;
import com.kairu.core.bus.SimpleEventBus;
import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;
import com.kairu.core.event.SessionCompletedEvent;
import com.kairu.core.persistence.GlobalConfigStore;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.persistence.sqlite.LegacyLocalMigrator;
import com.kairu.core.persistence.sqlite.SqliteConfigRepository;
import com.kairu.core.persistence.sqlite.SqliteDatabase;
import com.kairu.core.persistence.sqlite.SqliteSessionRepository;
import com.kairu.core.persistence.sqlite.SqliteTagRepository;
import com.kairu.core.user.UserStore;
import com.kairu.core.session.SessionCompletedPersistenceListener;
import com.kairu.core.session.SessionManager;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.TagRepository;
import com.kairu.core.time.Clock;
import com.kairu.core.time.RealClock;

public class Bootstrap{
  
  public static KairuApp createFileApp(){
    return new KairuApp(createFileContext());
  }

  public static ApplicationContext createFileContext(){
    return createFileContext(null);
  }

  public static ApplicationContext createFileContext(Clock clock){
    GlobalConfigStore global = new GlobalConfigStore(PersistencePaths.globalConfigFile());
    Path dataDir = global.getOrCreateDataDir();
    String userId = new UserStore(global).getOrCreateActiveUser().id();
    SqliteDatabase db = new SqliteDatabase(PersistencePaths.userDbFile(dataDir, userId));
    new LegacyLocalMigrator(db).migrateIfNeeded(
        PersistencePaths.configFile(),
        PersistencePaths.sessionsFile(),
        PersistencePaths.tagFile(),
        PersistencePaths.configDir());

    ConfigRepository configRepository = new SqliteConfigRepository(db);
    UserConfig config = loadOrCreateConfig(configRepository);
    Clock effectiveClock = clock != null ? clock : new RealClock(config.zoneId());
    return createSqliteContext(effectiveClock, config, configRepository, db);
  }

  private static ApplicationContext createSqliteContext(Clock clock, UserConfig config, ConfigRepository configRepository, SqliteDatabase db){
    EventBus bus = new SimpleEventBus();
    SessionRepository repository = new SqliteSessionRepository(db);
    SessionManager manager = CoreModule.createCore(bus, clock, config);
    TagRepository tagRepository = new SqliteTagRepository(db);
    SessionStatsService analytics = new SessionStatsService(repository, clock, config.dailyGoal());

    bus.subscribeListener(SessionCompletedEvent.class, new SessionCompletedPersistenceListener(repository));

    TagQuotaService quotas = new TagQuotaService(tagRepository, repository, clock);

    return new ApplicationContext(bus, repository, manager, tagRepository, analytics, quotas, config, configRepository);
  }


  public static KairuApp createInMemoryApp(Clock clock){
    return new KairuApp(createInMemoryContext(clock));
  }

  public static ApplicationContext createInMemoryContext(Clock clock){
    UserConfig config = UserConfig.defaults(PersistencePaths.configDir());
    return createInMemoryContext(clock, config);
  }

  public static ApplicationContext createInMemoryContext(Clock clock, UserConfig config){
    EventBus bus = new SimpleEventBus();
    SessionRepository repository =  PersistenceModule.initializeInMemorySessionPercistence();
    SessionManager manager = CoreModule.createCore(bus, clock, config);
    TagRepository tagRepository = PersistenceModule.initializeInMemoryTagPersistence();
    SessionStatsService analytics = new SessionStatsService(repository, clock, config.dailyGoal());

    bus.subscribeListener(SessionCompletedEvent.class, new SessionCompletedPersistenceListener(repository));

    TagQuotaService quotas = new TagQuotaService(tagRepository, repository, clock);

    return new ApplicationContext(bus, repository, manager, tagRepository, analytics, quotas, config, null);
  }

  private static UserConfig loadOrCreateConfig(ConfigRepository configRepository) {
    UserConfig config = configRepository.find();
    configRepository.save(config);
    return config;
  }
}
