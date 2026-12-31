package com.kairu.core.persistence.sqlite;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.session.Tag;

class SqliteTagRepositoryTest {

    @TempDir
    Path tempDir;

    private SqliteTagRepository repository;

    @BeforeEach
    void setup() {
        SqliteDatabase db = new SqliteDatabase(tempDir.resolve("kairu.db"));
        repository = new SqliteTagRepository(db);
    }

    @Test
    void saveAndFindNormalizesNameAndKeepsQuotas() {
        repository.save(new Tag("  Estudo ", 120, 600));

        Tag found = repository.findByName("ESTUDO").orElseThrow();
        assertEquals("estudo", found.getName());
        assertEquals(120, found.getDailyQuota());
        assertEquals(600, found.getWeeklyQuota());
    }

    @Test
    void savingSameNameUpdatesQuotasWithoutDuplicating() {
        repository.save(new Tag("foco", 60, null));
        repository.save(new Tag("FOCO", null, 300));

        assertEquals(1, repository.findAll().size());
        Tag found = repository.findByName("foco").orElseThrow();
        assertNull(found.getDailyQuota());
        assertEquals(300, found.getWeeklyQuota());
    }

    @Test
    void deleteByNameRemovesTag() {
        repository.save(new Tag("leitura", 30, null));
        repository.deleteByName("LEITURA");

        assertTrue(repository.findByName("leitura").isEmpty());
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void persistsAcrossRepositoryInstances() {
        repository.save(new Tag("java", 45, 200));
        SqliteTagRepository other = new SqliteTagRepository(
                new SqliteDatabase(tempDir.resolve("kairu.db")));

        assertEquals(45, other.findByName("java").orElseThrow().getDailyQuota());
    }
}
