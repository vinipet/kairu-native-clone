package com.kairu.core.app;

import java.util.Optional;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Statistics.SessionStatsService;
import com.kairu.core.Statistics.TagQuotaService;
import com.kairu.core.bus.EventBus;
import com.kairu.core.config.ConfigService;
import com.kairu.core.session.SessionManager;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.SessionRuntime;
import com.kairu.core.session.TagService;
import com.kairu.core.time.PomodoroTimer;

public class KairuApp {

    private final ApplicationContext context;
    private final ConfigService config;
    private final TagService tags;

    public KairuApp(ApplicationContext context) {
        this.context = context;
        this.config = new ConfigService(context);
        this.tags = new TagService(context.getTagRepository());
    }

    public ApplicationContext context() {
        return context;
    }

    public ConfigService config() {
        return config;
    }

    public TagService tags() {
        return tags;
    }

    public TagQuotaService quotas() {
        return context.getQuotas();
    }

    public SessionStatsService analytics() {
        return context.getAnalytics();
    }

    public SessionManager sessions() {
        return context.getManager();
    }

    public SessionRepository sessionRepository() {
        return context.getSessionRepository();
    }

    public EventBus bus() {
        return context.getBus();
    }

    public Optional<SessionSnapshot> currentSession() {
        SessionRuntime runtime = context.getManager().getCurrentRuntime();
        if (runtime == null) {
            return Optional.empty();
        }
        return Optional.of(new SessionSnapshot(
                runtime.getSessionId(),
                runtime.getTag().getName(),
                runtime.getDuration(),
                runtime.isRunning(),
                runtime.isPaused(),
                runtime.getTimer() instanceof PomodoroTimer));
    }
}
