package com.kairu.core.persistence;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class PersistencePathsTest {

    @Test
    void configAndDataDirsAreSeparatedByEnv() {
        Path configDir = PersistencePaths.configDir();
        Path dataDir = PersistencePaths.dataDir();

        assertEquals(PersistencePaths.env, configDir.getFileName().toString());
        assertEquals(PersistencePaths.env, dataDir.getFileName().toString());
        assertEquals(".config", configDir.getParent().getParent().getFileName().toString());
        assertEquals("kairu", configDir.getParent().getFileName().toString());
        assertEquals("share", dataDir.getParent().getParent().getFileName().toString());
        assertEquals(configDir, PersistencePaths.configFile().getParent());
        assertEquals(dataDir, PersistencePaths.sessionsFile().getParent());
        assertEquals(dataDir, PersistencePaths.tagFile().getParent());
    }
}
