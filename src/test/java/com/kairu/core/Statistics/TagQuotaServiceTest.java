package com.kairu.core.Statistics;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.kairu.core.Statistics.TagQuotaService.TagQuotaStatus;
import com.kairu.core.session.InMemorySessionRepository;
import com.kairu.core.session.InMemoryTagRepository;
import com.kairu.core.session.Session;
import com.kairu.core.session.Tag;
import com.kairu.core.time.Interval;
import com.kairu.core.time.ManualClock;

class TagQuotaServiceTest {

    private ManualClock clock;
    private InMemoryTagRepository tagRepository;
    private InMemorySessionRepository sessionRepository;
    private TagQuotaService service;

    @BeforeEach
    void setup() {
        clock = new ManualClock(Instant.parse("2026-12-27T12:00:00Z"), ZoneId.of("UTC"));
        tagRepository = new InMemoryTagRepository();
        sessionRepository = new InMemorySessionRepository();
        service = new TagQuotaService(tagRepository, sessionRepository, clock);
    }

    @Test
    void statusCountsDailyAndWeeklyInClockZone() {
        tagRepository.save(new Tag("estudo", 3, 5));
        tagRepository.save(new Tag("codigo", null, 4));
        tagRepository.save(new Tag("lazer"));

        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));
        addSession("estudo", Instant.parse("2026-12-27T10:00:00Z"));
        addSession("estudo", Instant.parse("2026-12-21T10:00:00Z"));
        addSession("estudo", Instant.parse("2026-12-20T10:00:00Z"));
        addSession("codigo", Instant.parse("2026-12-25T10:00:00Z"));
        addSession("lazer", Instant.parse("2026-12-27T09:00:00Z"));

        List<TagQuotaStatus> status = service.getStatus();

        assertEquals(2, status.size());
        assertEquals(new TagQuotaStatus("codigo", null, 0, 4, 1), status.get(0));
        assertEquals(new TagQuotaStatus("estudo", 3, 2, 5, 3), status.get(1));
    }

    @Test
    void suggestNextPrioritizesDailyPendingOverWeeklyDeficit() {
        tagRepository.save(new Tag("codigo", null, 10));
        tagRepository.save(new Tag("estudo", 3, 10));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));
        addSession("estudo", Instant.parse("2026-12-27T09:00:00Z"));

        assertEquals("estudo", service.suggestNext().orElseThrow().tag());

        tagRepository.save(new Tag("estudo", 2, 10));
        assertEquals("codigo", service.suggestNext().orElseThrow().tag());
    }

    @Test
    void suggestNextOrdersByDailyThenWeeklyDeficitThenName() {
        tagRepository.save(new Tag("zeta", 4, null));
        tagRepository.save(new Tag("alfa", 4, null));
        tagRepository.save(new Tag("beta", null, 5));

        assertEquals("alfa", service.suggestNext().orElseThrow().tag());

        tagRepository.save(new Tag("alfa", 0, null));
        assertEquals("zeta", service.suggestNext().orElseThrow().tag());

        tagRepository.save(new Tag("zeta", 0, null));
        assertEquals("beta", service.suggestNext().orElseThrow().tag());
    }

    @Test
    void isBlockedWhenAnyConfiguredQuotaIsReached() {
        tagRepository.save(new Tag("estudo", 2, 10));
        tagRepository.save(new Tag("codigo", 10, 1));
        tagRepository.save(new Tag("lazer"));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));
        addSession("estudo", Instant.parse("2026-12-27T09:00:00Z"));
        addSession("codigo", Instant.parse("2026-12-27T10:00:00Z"));

        assertTrue(service.isBlocked(new Tag("estudo")));
        assertFalse(service.hasPending(new Tag("estudo")));
        assertTrue(service.isBlocked(new Tag("codigo")));
        assertFalse(service.hasPending(new Tag("codigo")));
        assertFalse(service.isBlocked(new Tag("lazer")));
        assertFalse(service.hasPending(new Tag("lazer")));
        assertFalse(service.isBlocked(null));
    }

    @Test
    void suggestNextEmptyWhenAllQuotasReached() {
        tagRepository.save(new Tag("estudo", 1, 1));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));

        assertTrue(service.suggestNext().isEmpty());
    }

    private void addSession(String tagName, Instant start) {
        sessionRepository.save(new Session(
                UUID.randomUUID(),
                List.of(new Interval(start, start.plusSeconds(600))),
                new Tag(tagName)));
    }
}
