package com.kairu.core.Bootstrap;

import com.kairu.core.Statistics.SessionStatsService;
import com.kairu.core.Statistics.TagQuotaService;
import com.kairu.core.bus.EventBus;
import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;
import com.kairu.core.session.SessionManager;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.TagRepository;


public class ApplicationContext{
  private EventBus bus;
  private SessionRepository sessionRepository;
  private SessionManager manager;
  private TagRepository tagRepository;
  private SessionStatsService analytics;
  private TagQuotaService quotas;
  private UserConfig config;
  private ConfigRepository configRepository;
  

  public ApplicationContext(EventBus bus, SessionRepository repository, SessionManager manager, TagRepository tagRepository, SessionStatsService analytics, TagQuotaService quotas){
    this(bus, repository, manager, tagRepository, analytics, quotas, null, null);
  }

  public ApplicationContext(EventBus bus, SessionRepository repository, SessionManager manager, TagRepository tagRepository, SessionStatsService analytics, TagQuotaService quotas, UserConfig config, ConfigRepository configRepository){
    this.manager = manager;
    this.bus = bus;
    this.sessionRepository = repository;
    this.tagRepository = tagRepository;
    this.analytics = analytics;
    this.quotas = quotas;
    this.config = config;
    this.configRepository = configRepository;
  }

  public EventBus getBus() {
      return bus;
  }

  public SessionManager getManager() {
      return manager;
  }

  public SessionRepository getSessionRepository() {
      return sessionRepository;
  }

  public TagRepository getTagRepository() {
      return tagRepository;
  }

  public SessionStatsService getAnalytics() {
      return analytics;
  }

  public TagQuotaService getQuotas() {
      return quotas;
  }

  public UserConfig getConfig() {
      return config;
  }

  public void setConfig(UserConfig config) {
      this.config = config;
  }

  public ConfigRepository getConfigRepository() {
      return configRepository;
  }
}
