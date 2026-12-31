package com.kairu.core.persistence.sqlite;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.PersistencePaths;

public final class SqliteConfigRepository implements ConfigRepository {

    private final SqliteDatabase db;

    public SqliteConfigRepository(SqliteDatabase db) {
        this.db = db;
    }

    @Override
    public UserConfig find() {
        UserConfig defaults = UserConfig.defaults(PersistencePaths.configDir());
        Map<String, String> values = new HashMap<>();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT key, value FROM config");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) values.put(rs.getString("key"), rs.getString("value"));
        } catch (SQLException e) {
            System.err.printf("Aviso: erro ao ler config no DB (%s); usando valores padrao%n", e.getMessage());
            return defaults;
        }

        if (values.isEmpty()) {
            return defaults;
        }

        return new UserConfig(
                positiveInt(values.get("dailyGoal"), defaults.dailyGoal(), "dailyGoal"),
                resolveZone(values.get("timezone"), defaults.timezone()),
                positiveInt(values.get("focusMinutes"), defaults.focusMinutes(), "focusMinutes"),
                positiveInt(values.get("shortBreakMinutes"), defaults.shortBreakMinutes(), "shortBreakMinutes"),
                positiveInt(values.get("focusCountPerCycle"), defaults.focusCountPerCycle(), "focusCountPerCycle"),
                positiveInt(values.get("minSessionMinutes"), defaults.minSessionMinutes(), "minSessionMinutes"),
                resolvePath(values.get("luaDir"), defaults.luaDir()));
    }

    @Override
    public void save(UserConfig config) {
        if (config == null) throw new IllegalArgumentException("config nao pode ser nulo");
        Map<String, String> values = new HashMap<>();
        values.put("dailyGoal", String.valueOf(config.dailyGoal()));
        values.put("timezone", config.timezone());
        values.put("focusMinutes", String.valueOf(config.focusMinutes()));
        values.put("shortBreakMinutes", String.valueOf(config.shortBreakMinutes()));
        values.put("focusCountPerCycle", String.valueOf(config.focusCountPerCycle()));
        values.put("minSessionMinutes", String.valueOf(config.minSessionMinutes()));
        values.put("luaDir", config.luaDir());

        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO config(key, value) VALUES(?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
                for (var e : values.entrySet()) {
                    ps.setString(1, e.getKey());
                    ps.setString(2, e.getValue());
                    ps.addBatch();
                }
                ps.executeBatch();
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM config WHERE key = 'dataDir'")) {
                    del.executeUpdate();
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao salvar config no DB", e);
        }
    }

    private static int positiveInt(String value, int fallback, String field) {
        if (value == null || value.isBlank()) return fallback;
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) return parsed;
        } catch (NumberFormatException ignored) {
        }
        System.err.printf("Aviso: %s invalido ('%s'); usando %d%n", field, value, fallback);
        return fallback;
    }

    private static String resolveZone(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return ZoneId.of(value.trim()).getId();
        } catch (DateTimeException e) {
            System.err.printf("Aviso: timezone '%s' invalido; usando %s%n", value, fallback);
            return fallback;
        }
    }

    private static String resolvePath(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.trim();
    }
}
