package com.kairu.core.persistence.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.config.UserConfig;

class FileConfigRepositoryTest {

    @TempDir
    Path tempDir;

    Path configFile;
    FileConfigRepository repository;

    @BeforeEach
    void setup() {
        configFile = tempDir.resolve("dev").resolve("config");
        repository = new FileConfigRepository(configFile);
    }

    @Test
    void saveCreatesConfigDirectoryLazily() {
        assertFalse(Files.exists(configFile.getParent()));

        repository.save(UserConfig.defaults(configFile.getParent()));

        assertTrue(Files.exists(configFile));
        assertTrue(Files.isDirectory(configFile.getParent()));
    }

    @Test
    void findDoesNotCreateDirectoryOrFile() {
        UserConfig config = repository.find();
        assertEquals(UserConfig.defaults(configFile.getParent()), config);
        assertFalse(Files.exists(configFile.getParent()));
    }

    @Test
    void saveAndFindRoundTrip() {
        UserConfig config = new UserConfig(4, "UTC", 25, 7, 3, 10, "/tmp/kairu-lua", "/tmp/kairu-data");

        repository.save(config);

        assertEquals(config, repository.find());
    }

    @Test
    void findFallsBackPerFieldOnMissingOrInvalidValues() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile,
                "dailyGoal = 0\n"
                        + "timezone = \n"
                        + "focusMinutes = -5\n"
                        + "shortBreakMinutes = nope\n"
                        + "focusCountPerCycle = 0\n"
                        + "minSessionMinutes = -1\n"
                        + "luaDir = \n"
                        + "dataDir = \n");

        UserConfig found = repository.find();
        UserConfig expected = UserConfig.defaults(configFile.getParent());
        assertEquals(expected.dailyGoal(), found.dailyGoal());
        assertEquals(expected.timezone(), found.timezone());
        assertEquals(expected.focusMinutes(), found.focusMinutes());
        assertEquals(expected.shortBreakMinutes(), found.shortBreakMinutes());
        assertEquals(expected.focusCountPerCycle(), found.focusCountPerCycle());
        assertEquals(expected.minSessionMinutes(), found.minSessionMinutes());
        assertEquals(expected.luaDir(), found.luaDir());
        assertEquals(expected.dataDir(), found.dataDir());
    }

    @Test
    void findFallsBackOnInvalidTimezoneAndKeepsValidFields() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, "dailyGoal = 5\ntimezone = Marte/Marte\n");

        UserConfig config = repository.find();

        assertEquals(5, config.dailyGoal());
        assertEquals(ZoneId.systemDefault().getId(), config.timezone());
    }

    @Test
    void saveGeneratesHumanEditableConfigWithoutExtension() throws IOException {
        repository.save(UserConfig.defaults(configFile.getParent()));

        String content = Files.readString(configFile);
        assertTrue(content.contains("dailyGoal = 3"));
        assertTrue(content.contains("focusMinutes = 20"));
        assertTrue(content.contains("shortBreakMinutes = 5"));
        assertTrue(content.contains("focusCountPerCycle = 4"));
        assertTrue(content.contains("minSessionMinutes = 5"));
        assertTrue(content.contains("luaDir = "));
        assertTrue(content.contains("dataDir = "));
        assertFalse(configFile.getFileName().toString().endsWith(".json"));
    }
}
