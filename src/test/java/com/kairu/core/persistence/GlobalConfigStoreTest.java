package com.kairu.core.persistence;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.user.UserStore;

class GlobalConfigStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void dataDirDefaultsAndPersistsInGlobalFile() {
        Path file = tempDir.resolve("cfg").resolve("global");
        GlobalConfigStore store = new GlobalConfigStore(file);

        assertEquals(PersistencePaths.dataDir(), store.getOrCreateDataDir());
        assertTrue(Files.exists(file));

        Path custom = tempDir.resolve("meus-dados");
        store.updateDataDir(custom.toString());

        GlobalConfigStore fresh = new GlobalConfigStore(file);
        assertEquals(custom, fresh.getOrCreateDataDir());
        assertEquals(custom, store.getOrCreateDataDir());
    }

    @Test
    void userStoreUsesGlobalDataDirForProfilesAndDbs() {
        Path file = tempDir.resolve("global");
        GlobalConfigStore global = new GlobalConfigStore(file);
        Path customDataDir = tempDir.resolve("custom-root");
        global.updateDataDir(customDataDir.toString());

        UserStore users = new UserStore(global);
        var created = users.createUser("Ana");
        users.switchActiveUser(created.id());

        assertTrue(Files.exists(customDataDir.resolve("users").resolve(created.id()).resolve("kairu.db")));
        assertFalse(Files.exists(tempDir.resolve("users")), "nao deve usar pasta default quando data_dir global foi definido");
    }

    @Test
    void updateDataDirRejectsBlank() {
        GlobalConfigStore store = new GlobalConfigStore(tempDir.resolve("global"));
        assertThrows(IllegalArgumentException.class, () -> store.updateDataDir("  "));
        assertThrows(IllegalArgumentException.class, () -> store.updateDataDir(null));
    }
}
