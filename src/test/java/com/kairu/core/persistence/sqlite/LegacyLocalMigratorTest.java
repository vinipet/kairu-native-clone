package com.kairu.core.persistence.sqlite;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.GsonFactory;
import com.kairu.core.persistence.repository.FileConfigRepository;
import com.kairu.core.persistence.repository.FileSessionRepository;
import com.kairu.core.persistence.repository.FileTagRepository;
import com.kairu.core.session.Session;
import com.kairu.core.session.Tag;
import com.kairu.core.time.Interval;

class LegacyLocalMigratorTest {

    @TempDir
    Path tempDir;

    @Test
    void migratesConfigTagsAndSessionsKeepingLegacyFiles() throws Exception {
        Path configFile = tempDir.resolve("config");
        Path sessionsFile = tempDir.resolve("sessions.jsonl");
        Path tagsFile = tempDir.resolve("tags.json");
        Path configDir = tempDir.resolve("cfg");

        UserConfig legacyConfig = new UserConfig(6, "UTC", 40, 8, 3, 12, "/tmp/lua", tempDir.toString());
        new FileConfigRepository(configFile).save(legacyConfig);

        FileTagRepository legacyTags = new FileTagRepository(tagsFile, GsonFactory.create());
        legacyTags.save(new Tag("estudo", 120, 600));

        FileSessionRepository legacySessions = new FileSessionRepository(sessionsFile, GsonFactory.create());
        Instant base = Instant.parse("2026-12-29T10:00:00Z");
        Session withTag = new Session(UUID.randomUUID(),
                List.of(new Interval(base, base.plusSeconds(600)),
                        new Interval(base.plusSeconds(700), base.plusSeconds(1300))),
                new Tag("estudo"));
        Session orphanTag = new Session(UUID.randomUUID(),
                List.of(new Interval(base.plusSeconds(3600), base.plusSeconds(4200))),
                new Tag("leitura"));
        legacySessions.save(withTag);
        legacySessions.save(orphanTag);

        SqliteDatabase db = new SqliteDatabase(tempDir.resolve("users").resolve("u1").resolve("kairu.db"));
        LegacyLocalMigrator migrator = new LegacyLocalMigrator(db);
        migrator.migrateIfNeeded(configFile, sessionsFile, tagsFile, configDir);

        assertEquals(legacyConfig, new SqliteConfigRepository(db).find());

        SqliteTagRepository tags = new SqliteTagRepository(db);
        assertEquals(120, tags.findByName("estudo").orElseThrow().getDailyQuota());
        assertTrue(tags.findByName("leitura").isPresent(), "tag de sessao orfa deve ser criada");

        List<Session> migratedSessions = new SqliteSessionRepository(db).findAll();
        assertEquals(2, migratedSessions.size());
        Session loaded = new SqliteSessionRepository(db).findById(withTag.sessionId).orElseThrow();
        assertEquals(2, loaded.getIntervals().size());
        assertEquals(withTag.getTotalDuration(), loaded.getTotalDuration());

        assertTrue(Files.exists(configFile));
        assertTrue(Files.exists(tagsFile));
        assertTrue(Files.exists(sessionsFile));

        // segunda execução não duplica nem sobrescreve config já alterada no DB
        SqliteConfigRepository sqliteConfig = new SqliteConfigRepository(db);
        UserConfig changed = new UserConfig(2, "UTC", 25, 5, 4, 5, "/tmp/lua", tempDir.toString());
        sqliteConfig.save(changed);
        migrator.migrateIfNeeded(configFile, sessionsFile, tagsFile, configDir);

        assertEquals(2, new SqliteSessionRepository(db).findAll().size());
        assertEquals(changed, sqliteConfig.find());
    }

    @Test
    void migratesDefaultsWhenLegacyFilesAbsent() {
        Path configDir = tempDir.resolve("cfg");
        SqliteDatabase db = new SqliteDatabase(tempDir.resolve("kairu.db"));

        new LegacyLocalMigrator(db).migrateIfNeeded(
                tempDir.resolve("missing-config"),
                tempDir.resolve("missing.jsonl"),
                tempDir.resolve("missing-tags.json"),
                configDir);

        assertEquals(UserConfig.defaults(configDir), new SqliteConfigRepository(db).find());
        assertTrue(new SqliteSessionRepository(db).findAll().isEmpty());
        assertTrue(new SqliteTagRepository(db).findAll().isEmpty());
    }
}
