package com.kairu.core.persistence.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.ZoneId;

import com.google.gson.Gson;
import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;

public class FileConfigRepository implements ConfigRepository {

    private static final class RawConfig {
        Integer dailyGoal;
        String timezone;
        Integer focusMinutes;
        Integer shortBreakMinutes;
        Integer focusCountPerCycle;
    }

    private final Path file;
    private final Gson gson;

    public FileConfigRepository(Path file, Gson gson) {
        this.file = file;
        this.gson = gson;
    }

    @Override
    public UserConfig find() {
        UserConfig defaults = UserConfig.defaults();
        if (!Files.exists(file)) {
            return defaults;
        }

        RawConfig raw;
        try {
            String json = Files.readString(file);
            raw = json.isBlank() ? null : gson.fromJson(json, RawConfig.class);
        } catch (IOException | RuntimeException e) {
            System.err.printf("Aviso: erro ao ler config.json (%s); usando valores padrao%n", e.getMessage());
            return defaults;
        }
        if (raw == null) {
            return defaults;
        }

        return new UserConfig(
                positiveOr(raw.dailyGoal, defaults.dailyGoal()),
                resolveZone(raw.timezone, defaults.timezone()),
                positiveOr(raw.focusMinutes, defaults.focusMinutes()),
                positiveOr(raw.shortBreakMinutes, defaults.shortBreakMinutes()),
                positiveOr(raw.focusCountPerCycle, defaults.focusCountPerCycle()));
    }

    @Override
    public void save(UserConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config nao pode ser nulo");
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(
                    file,
                    gson.toJson(config),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao salvar config.json", e);
        }
    }

    private static int positiveOr(Integer value, int fallback) {
        return value != null && value > 0 ? value : fallback;
    }

    private static String resolveZone(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return ZoneId.of(value.trim()).getId();
        } catch (DateTimeException e) {
            System.err.printf("Aviso: timezone '%s' invalido; usando %s%n", value, fallback);
            return fallback;
        }
    }
}
