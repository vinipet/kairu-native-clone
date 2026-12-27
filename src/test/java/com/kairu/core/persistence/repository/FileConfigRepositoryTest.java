package com.kairu.core.persistence.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.Gson;
import com.kairu.core.config.UserConfig;

class FileConfigRepositoryTest {

    @TempDir
    Path tempDir;

    Path configFile;
    FileConfigRepository repository;

    @BeforeEach
    void setup() {
        configFile = tempDir.resolve("dev").resolve("config.json");
        repository = new FileConfigRepository(configFile, new Gson());
    }

    @Test
    void saveCreatesConfigDirectoryLazily() {
        assertFalse(Files.exists(configFile.getParent()));

        repository.save(UserConfig.defaults());

        assertTrue(Files.exists(configFile));
        assertTrue(Files.isDirectory(configFile.getParent()));
    }

    @Test
    void findDoesNotCreateDirectoryOrFile() {
        assertEquals(UserConfig.defaults(), repository.find());
        assertFalse(Files.exists(configFile.getParent()));
    }

    @Test
    void saveAndFindRoundTrip() {
        UserConfig config = new UserConfig(4, "UTC", 25, 7, 3);

        repository.save(config);

        assertEquals(config, repository.find());
    }

    @Test
    void findFallsBackPerFieldOnMissingOrInvalidValues() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile,
                "{\"dailyGoal\":0,\"timezone\":null,\"focusMinutes\":-5,\"shortBreakMinutes\":null,\"focusCountPerCycle\":0}");

        UserConfig expected = UserConfig.defaults();
        assertEquals(expected.dailyGoal(), repository.find().dailyGoal());
        assertEquals(expected.timezone(), repository.find().timezone());
        assertEquals(expected.focusMinutes(), repository.find().focusMinutes());
        assertEquals(expected.shortBreakMinutes(), repository.find().shortBreakMinutes());
        assertEquals(expected.focusCountPerCycle(), repository.find().focusCountPerCycle());
    }

    @Test
    void findFallsBackOnInvalidTimezoneAndKeepsValidFields() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, "{\"dailyGoal\":5,\"timezone\":\"Marte/Marte\"}");

        UserConfig config = repository.find();

        assertEquals(5, config.dailyGoal());
        assertEquals(ZoneId.systemDefault().getId(), config.timezone());
    }

    @Test
    void findReturnsDefaultsOnMalformedJson() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, "{invalido");

        assertEquals(UserConfig.defaults(), repository.find());
    }
}
