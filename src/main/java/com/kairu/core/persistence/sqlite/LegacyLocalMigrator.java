package com.kairu.core.persistence.sqlite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

import com.kairu.core.config.ConfigRepository;
import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.GsonFactory;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.persistence.repository.FileConfigRepository;
import com.kairu.core.persistence.repository.FileSessionRepository;
import com.kairu.core.persistence.repository.FileTagRepository;
import com.kairu.core.session.Session;
import com.kairu.core.session.Tag;

public final class LegacyLocalMigrator {

    private final SqliteDatabase db;

    public LegacyLocalMigrator(SqliteDatabase db) {
        this.db = db;
    }

    public void migrateIfNeeded(Path legacyConfigFile, Path legacySessionsFile, Path legacyTagsFile, Path configDir) {
        if (isMigrated()) return;

        try {
            migrateConfig(legacyConfigFile, configDir);
            migrateTags(legacyTagsFile);
            migrateSessions(legacySessionsFile);
            markMigrated();
        } catch (Exception e) {
            System.err.printf("Aviso: falha ao migrar dados legados (%s). DB novo sera usado.%n", e.getMessage());
        }
    }

    private boolean isMigrated() {
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT value FROM meta WHERE key = 'migrated_legacy'")) {
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && "1".equals(rs.getString("value"));
            }
        } catch (SQLException e) {
            return false;
        }
    }

    private void markMigrated() {
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO meta(key,value) VALUES('migrated_legacy','1') ON CONFLICT(key) DO UPDATE SET value='1'")) {
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao marcar migração", e);
        }
    }

    private void migrateConfig(Path legacyConfigFile, Path configDir) {
        SqliteConfigRepository sqliteConfig = new SqliteConfigRepository(db);
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM config");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next() && rs.getInt(1) > 0) return;
        } catch (SQLException ignored) {
        }

        UserConfig config;
        if (Files.exists(legacyConfigFile)) {
            ConfigRepository legacy = new FileConfigRepository(legacyConfigFile);
            config = legacy.find();
        } else {
            config = UserConfig.defaults(configDir);
        }
        // dataDir antigo deixa de ser relevante (DB por user), mas mantemos campo por compatibilidade.
        sqliteConfig.save(config);
    }

    private void migrateTags(Path legacyTagsFile) {
        if (!Files.exists(legacyTagsFile)) return;
        FileTagRepository legacy = new FileTagRepository(legacyTagsFile, GsonFactory.create());
        SqliteTagRepository sqlite = new SqliteTagRepository(db);
        for (Tag tag : legacy.findAll()) {
            try {
                sqlite.save(tag);
            } catch (Exception e) {
                System.err.printf("Aviso: falha ao migrar tag '%s' (%s)%n", tag.getName(), e.getMessage());
            }
        }
    }

    private void migrateSessions(Path legacySessionsFile) {
        if (!Files.exists(legacySessionsFile)) return;
        FileSessionRepository legacy = new FileSessionRepository(legacySessionsFile, GsonFactory.create());
        SqliteSessionRepository sqlite = new SqliteSessionRepository(db);
        SqliteTagRepository tags = new SqliteTagRepository(db);
        for (Session session : legacy.findAll()) {
            try {
                if (session.getTag() != null && tags.findByName(session.getTag().getName()).isEmpty()) {
                    tags.save(session.getTag());
                }
                sqlite.save(session);
            } catch (Exception e) {
                System.err.printf("Aviso: falha ao migrar sessao %s (%s)%n", session.sessionId, e.getMessage());
            }
        }
    }
}
