package com.kairu.core.persistence.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;

public class FileConfigRepository implements ConfigRepository {

    private final Path file;
    private final Path configDir;

    public FileConfigRepository(Path file) {
        this.file = file;
        this.configDir = file.getParent();
    }

    @Override
    public UserConfig find() {
        UserConfig defaults = UserConfig.defaults(configDir);
        if (!Files.exists(file)) {
            return defaults;
        }

        Map<String, String> values = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(file)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int sep = trimmed.indexOf('=');
                if (sep < 0) {
                    continue;
                }
                String key = trimmed.substring(0, sep).trim();
                String value = trimmed.substring(sep + 1).trim();
                if (!key.isEmpty()) {
                    values.put(key, value);
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.printf("Aviso: erro ao ler config (%s); usando valores padrao%n", e.getMessage());
            return defaults;
        }

        return new UserConfig(
                positiveInt(values.get("dailyGoal"), defaults.dailyGoal(), "dailyGoal"),
                resolveZone(values.get("timezone"), defaults.timezone()),
                positiveInt(values.get("focusMinutes"), defaults.focusMinutes(), "focusMinutes"),
                positiveInt(values.get("shortBreakMinutes"), defaults.shortBreakMinutes(), "shortBreakMinutes"),
                positiveInt(values.get("focusCountPerCycle"), defaults.focusCountPerCycle(), "focusCountPerCycle"),
                positiveInt(values.get("minSessionMinutes"), defaults.minSessionMinutes(), "minSessionMinutes"),
                resolvePath(values.get("luaDir"), defaults.luaDir()),
                resolvePath(values.get("dataDir"), defaults.dataDir()));
    }

    @Override
    public void save(UserConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config nao pode ser nulo");
        }
        String content = "# kairu config\n"
                + "# arquivo gerado automaticamente; edite os valores ou use o menu config no app\n"
                + "# luaDir aponta para a pasta de mods lua (pode ficar fora desta pasta)\n"
                + "# dataDir guarda sessions/tags (mude com cuidado; nao migra dados automaticamente)\n"
                + "dailyGoal = " + config.dailyGoal() + "\n"
                + "timezone = " + config.timezone() + "\n"
                + "focusMinutes = " + config.focusMinutes() + "\n"
                + "shortBreakMinutes = " + config.shortBreakMinutes() + "\n"
                + "focusCountPerCycle = " + config.focusCountPerCycle() + "\n"
                + "minSessionMinutes = " + config.minSessionMinutes() + "\n"
                + "luaDir = " + config.luaDir() + "\n"
                + "dataDir = " + config.dataDir() + "\n";
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao salvar config", e);
        }
    }

    private static int positiveInt(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
        }
        System.err.printf("Aviso: %s invalido ('%s'); usando %d%n", field, value, fallback);
        return fallback;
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

    private static String resolvePath(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
