package com.kairu.core.user;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.GlobalConfigStore;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.persistence.sqlite.SqliteConfigRepository;
import com.kairu.core.persistence.sqlite.SqliteDatabase;

class UserStoreTest {

    @TempDir
    Path tempDir;

    private GlobalConfigStore global;
    private Path usersDir;
    private UserStore store;

    @BeforeEach
    void setup() {
        global = new GlobalConfigStore(tempDir.resolve("global"));
        usersDir = tempDir.resolve("users");
        store = new UserStore(global, usersDir);
    }

    @Test
    void createsDefaultActiveUserOnFirstAccess() {
        UserProfile active = store.getActiveUser();

        assertEquals("local", active.name());
        assertEquals(active.id(), global.getOrCreateActiveUserId());
        assertTrue(Files.exists(usersDir.resolve(active.id()).resolve("profile")));
        assertEquals(1, store.listUsers().size());
    }

    @Test
    void createUserInitializesDbAndDefaultConfig() {
        UserProfile created = store.createUser("Ana");

        assertTrue(Files.exists(usersDir.resolve(created.id()).resolve("kairu.db")));
        SqliteConfigRepository configs = new SqliteConfigRepository(
                new SqliteDatabase(usersDir.resolve(created.id()).resolve("kairu.db")));
        assertEquals(UserConfig.defaults(PersistencePaths.configDir()), configs.find());
    }

    @Test
    void createUserRejectsDuplicateNameCaseInsensitive() {
        store.createUser("Ana");
        assertThrows(IllegalArgumentException.class, () -> store.createUser("ANA"));
        assertThrows(IllegalArgumentException.class, () -> store.createUser("  "));
    }

    @Test
    void switchActiveUserPersistsAcrossInstances() {
        UserProfile ana = store.createUser("Ana");
        store.switchActiveUser(ana.id());

        UserStore fresh = new UserStore(
                new GlobalConfigStore(tempDir.resolve("global")), usersDir);
        assertEquals(ana.id(), fresh.getActiveUser().id());
    }

    @Test
    void switchAndRenameRejectInvalidTargets() {
        UserProfile ana = store.createUser("Ana");
        assertThrows(IllegalArgumentException.class, () -> store.switchActiveUser("nao-existe"));
        assertThrows(IllegalArgumentException.class, () -> store.renameUser("nao-existe", "Bia"));

        store.createUser("Bia");
        assertThrows(IllegalArgumentException.class, () -> store.renameUser(ana.id(), "bia"));
        assertEquals("Aninha", store.renameUser(ana.id(), "Aninha").name());
    }

    @Test
    void deleteUserRefusesActiveAndRemovesInactiveDirectory() throws Exception {
        UserProfile ana = store.createUser("Ana");
        String activeId = store.getActiveUser().id();

        assertThrows(IllegalArgumentException.class, () -> store.deleteUser(activeId));
        assertThrows(IllegalArgumentException.class, () -> store.deleteUser("nao-existe"));

        assertTrue(Files.exists(usersDir.resolve(ana.id())));
        store.deleteUser(ana.id());
        assertFalse(Files.exists(usersDir.resolve(ana.id())));
        assertTrue(store.findById(ana.id()).isEmpty());
    }

    @Test
    void findByIdRecoversLegacyDbWithoutProfileFile() {
        String id = "legacy-id";
        new SqliteDatabase(usersDir.resolve(id).resolve("kairu.db"));

        UserProfile recovered = store.findById(id).orElseThrow();
        assertEquals(id, recovered.id());
        assertTrue(Files.exists(usersDir.resolve(id).resolve("profile")));
    }
}
