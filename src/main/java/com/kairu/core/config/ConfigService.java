package com.kairu.core.config;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.DateTimeException;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.persistence.PersistencePaths;

public class ConfigService {

    private final ApplicationContext context;

    public ConfigService(ApplicationContext context) {
        this.context = context;
    }

    public UserConfig current() {
        UserConfig config = context.getConfig();
        if (config != null) {
            return config;
        }
        return UserConfig.defaults(Path.of(System.getProperty("user.home"), ".config", "kairu", PersistencePaths.env));
    }

    public UserConfig updateDailyGoal(int value) {
        UserConfig c = current();
        return save(new UserConfig(requirePositive(value, "dailyGoal"), c.timezone(), c.focusMinutes(), c.shortBreakMinutes(), c.focusCountPerCycle(), c.minSessionMinutes(), c.luaDir(), c.dataDir()));
    }

    public UserConfig updateFocusMinutes(int value) {
        UserConfig c = current();
        return save(new UserConfig(c.dailyGoal(), c.timezone(), requirePositive(value, "focusMinutes"), c.shortBreakMinutes(), c.focusCountPerCycle(), c.minSessionMinutes(), c.luaDir(), c.dataDir()));
    }

    public UserConfig updateShortBreakMinutes(int value) {
        UserConfig c = current();
        return save(new UserConfig(c.dailyGoal(), c.timezone(), c.focusMinutes(), requirePositive(value, "shortBreakMinutes"), c.focusCountPerCycle(), c.minSessionMinutes(), c.luaDir(), c.dataDir()));
    }

    public UserConfig updateFocusCountPerCycle(int value) {
        UserConfig c = current();
        return save(new UserConfig(c.dailyGoal(), c.timezone(), c.focusMinutes(), c.shortBreakMinutes(), requirePositive(value, "focusCountPerCycle"), c.minSessionMinutes(), c.luaDir(), c.dataDir()));
    }

    public UserConfig updateMinSessionMinutes(int value) {
        UserConfig c = current();
        return save(new UserConfig(c.dailyGoal(), c.timezone(), c.focusMinutes(), c.shortBreakMinutes(), c.focusCountPerCycle(), requirePositive(value, "minSessionMinutes"), c.luaDir(), c.dataDir()));
    }

    public UserConfig updateTimezone(String timezone) {
        UserConfig c = current();
        if (timezone == null || timezone.isBlank()) {
            throw new IllegalArgumentException("timezone invalido");
        }
        try {
            ZoneId zone = ZoneId.of(timezone.trim());
            return save(new UserConfig(c.dailyGoal(), zone.getId(), c.focusMinutes(), c.shortBreakMinutes(), c.focusCountPerCycle(), c.minSessionMinutes(), c.luaDir(), c.dataDir()));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("timezone invalido");
        }
    }

    public UserConfig updateLuaDir(String luaDir) {
        UserConfig c = current();
        String value = requirePath(luaDir, "luaDir");
        return save(new UserConfig(c.dailyGoal(), c.timezone(), c.focusMinutes(), c.shortBreakMinutes(), c.focusCountPerCycle(), c.minSessionMinutes(), value, c.dataDir()));
    }

    public UserConfig updateDataDir(String dataDir) {
        UserConfig c = current();
        String value = requirePath(dataDir, "dataDir");
        return save(new UserConfig(c.dailyGoal(), c.timezone(), c.focusMinutes(), c.shortBreakMinutes(), c.focusCountPerCycle(), c.minSessionMinutes(), c.luaDir(), value));
    }

    private UserConfig save(UserConfig config) {
        ConfigRepository repo = context.getConfigRepository();
        if (repo == null) {
            throw new IllegalStateException("Config indisponivel neste contexto.");
        }
        repo.save(config);
        context.setConfig(config);
        return config;
    }

    private static int requirePositive(int value, String field) {
        if (value <= 0) {
            throw new IllegalArgumentException(field + " invalido");
        }
        return value;
    }

    private static String requirePath(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " invalido");
        }
        return Path.of(value.trim()).toString();
    }
}
