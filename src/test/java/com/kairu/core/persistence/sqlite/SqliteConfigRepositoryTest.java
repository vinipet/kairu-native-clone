package com.kairu.core.persistence.sqlite;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.PersistencePaths;

class SqliteConfigRepositoryTest {

    @TempDir
    Path tempDir;

    private SqliteDatabase db;
    private SqliteConfigRepository repository;

    @BeforeEach
    void setup() {
        db = new SqliteDatabase(tempDir.resolve("kairu.db"));
        repository = new SqliteConfigRepository(db);
    }

    @Test
    void emptyDbReturnsDefaults() {
        assertEquals(UserConfig.defaults(PersistencePaths.configDir()), repository.find());
    }

    @Test
    void saveAndFindRoundTrip() {
        UserConfig config = new UserConfig(5, "UTC", 30, 10, 2, 15, "/tmp/lua", "/tmp/data");
        repository.save(config);

        assertEquals(config, repository.find());
    }

    @Test
    void invalidValuesFallBackToDefaultsPerField() throws Exception {
        try (Connection conn = db.connect(); Statement st = conn.createStatement()) {
            st.execute("INSERT INTO config(key, value) VALUES('dailyGoal', '-2')");
            st.execute("INSERT INTO config(key, value) VALUES('timezone', 'Not/AZone')");
            st.execute("INSERT INTO config(key, value) VALUES('focusMinutes', '50')");
        }

        UserConfig defaults = UserConfig.defaults(PersistencePaths.configDir());
        UserConfig loaded = repository.find();
        assertEquals(defaults.dailyGoal(), loaded.dailyGoal());
        assertEquals(defaults.timezone(), loaded.timezone());
        assertEquals(50, loaded.focusMinutes());
    }
}
