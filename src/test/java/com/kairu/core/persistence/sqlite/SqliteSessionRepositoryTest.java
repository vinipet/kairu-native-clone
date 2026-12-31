package com.kairu.core.persistence.sqlite;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kairu.core.session.Session;
import com.kairu.core.session.Tag;
import com.kairu.core.time.Interval;

class SqliteSessionRepositoryTest {

    @TempDir
    Path tempDir;

    private SqliteDatabase db;
    private SqliteSessionRepository repository;

    @BeforeEach
    void setup() {
        db = new SqliteDatabase(tempDir.resolve("kairu.db"));
        repository = new SqliteSessionRepository(db);
    }

    @Test
    void saveAndFindByIdPreservesIntervalsAndTotalDuration() {
        Instant base = Instant.parse("2026-12-30T12:00:00Z");
        List<Interval> intervals = List.of(
                new Interval(base, base.plusSeconds(600)),
                new Interval(base.plusSeconds(900), base.plusSeconds(1500)));
        Session session = new Session(UUID.randomUUID(), intervals, new Tag("Estudo"));

        repository.save(session);

        Session loaded = repository.findById(session.sessionId).orElseThrow();
        assertEquals(session.sessionId, loaded.sessionId);
        assertEquals("estudo", loaded.getTag().getName());
        assertEquals(2, loaded.getIntervals().size());
        assertEquals(intervals.get(0).start, loaded.getIntervals().get(0).start);
        assertEquals(intervals.get(1).end, loaded.getIntervals().get(1).end);
        assertEquals(Duration.ofSeconds(1200), loaded.getTotalDuration());
        assertEquals(base, loaded.getStartedAt());
        assertEquals(base.plusSeconds(1500), loaded.getEndedAt());
    }

    @Test
    void findAllOrdersByStartedAtAscending() {
        Instant base = Instant.parse("2026-12-30T12:00:00Z");
        Session later = sessionAt(base.plusSeconds(3600), "b");
        Session earlier = sessionAt(base, "a");

        repository.save(later);
        repository.save(earlier);

        List<Session> all = repository.findAll();
        assertEquals(2, all.size());
        assertEquals(earlier.sessionId, all.get(0).sessionId);
        assertEquals(later.sessionId, all.get(1).sessionId);
    }

    @Test
    void saveIsIdempotentPerSessionId() {
        Session session = sessionAt(Instant.parse("2026-12-30T12:00:00Z"), "foco");
        repository.save(session);
        repository.save(session);

        assertEquals(1, repository.findAll().size());
        assertEquals(1, repository.findById(session.sessionId).orElseThrow().getIntervals().size());
    }

    @Test
    void findByIdUnknownReturnsEmpty() {
        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
        assertTrue(repository.findById(null).isEmpty());
    }

    @Test
    void sessionKeepsTagSnapshotEvenIfTagDeleted() {
        SqliteTagRepository tags = new SqliteTagRepository(db);
        tags.save(new Tag("foco", 60, null));
        Session session = sessionAt(Instant.parse("2026-12-30T12:00:00Z"), "foco");
        repository.save(session);

        tags.deleteByName("foco");

        assertEquals("foco", repository.findById(session.sessionId).orElseThrow().getTag().getName());
        assertEquals(1, repository.findAll().size());
        assertEquals("foco", repository.findAll().get(0).getTag().getName());
    }

    @Test
    void renamingOrRecreatingTagDoesNotRewritePastSessions() {
        SqliteTagRepository tags = new SqliteTagRepository(db);
        tags.save(new Tag("foco", 60, null));
        Session session = sessionAt(Instant.parse("2026-12-30T12:00:00Z"), "foco");
        repository.save(session);

        tags.deleteByName("foco");
        tags.save(new Tag("leitura", 30, null));
        tags.save(new Tag("foco", 999, null));

        Session loaded = repository.findById(session.sessionId).orElseThrow();
        assertEquals("foco", loaded.getTag().getName());
        assertNull(loaded.getTag().getDailyQuota(), "quota da tag nova nao contamina snapshot da sessao");
    }

    @Test
    void sessionCanBeSavedWithoutExistingTagDefinition() {
        Session session = sessionAt(Instant.parse("2026-12-30T12:00:00Z"), "avulsa");
        repository.save(session);

        assertEquals("avulsa", repository.findById(session.sessionId).orElseThrow().getTag().getName());
        assertTrue(new SqliteTagRepository(db).findAll().isEmpty());
    }

    private static Session sessionAt(Instant start, String tagName) {
        return new Session(
                UUID.randomUUID(),
                List.of(new Interval(start, start.plusSeconds(600))),
                new Tag(tagName));
    }
}
