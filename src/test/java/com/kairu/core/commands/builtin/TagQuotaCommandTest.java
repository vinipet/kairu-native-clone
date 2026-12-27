package com.kairu.core.commands.builtin;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Bootstrap.Bootstrap;
import com.kairu.core.session.Session;
import com.kairu.core.session.Tag;
import com.kairu.core.time.Interval;
import com.kairu.core.time.ManualClock;

class TagQuotaCommandTest {

    private ApplicationContext context;
    private ManualClock clock;

    @BeforeEach
    void setup() {
        clock = new ManualClock(Instant.parse("2026-12-27T12:00:00Z"), ZoneId.of("UTC"));
        context = Bootstrap.createInMemoryContext(clock);
        context.getTagRepository().save(new Tag("estudo"));
        context.getTagRepository().save(new Tag("codigo"));
    }

    @Test
    void setDailyAndWeeklyQuotasIndependently() {
        assertTrue(new TagQuotaCommand(context, scanner("1\nestudo\n2")).execute(new String[]{}).isSuccess());
        assertTrue(new TagQuotaCommand(context, scanner("2\nestudo\n5")).execute(new String[]{}).isSuccess());

        Tag estudo = context.getTagRepository().findByName("estudo").orElseThrow();
        assertEquals(2, estudo.getDailyQuota());
        assertEquals(5, estudo.getWeeklyQuota());
        Tag codigo = context.getTagRepository().findByName("codigo").orElseThrow();
        assertNull(codigo.getDailyQuota());
        assertNull(codigo.getWeeklyQuota());
    }

    @Test
    void removeOnlyDailyQuota() {
        context.getTagRepository().save(new Tag("estudo", 3, 10));

        assertTrue(new TagQuotaCommand(context, scanner("3\nestudo")).execute(new String[]{}).isSuccess());

        Tag estudo = context.getTagRepository().findByName("estudo").orElseThrow();
        assertNull(estudo.getDailyQuota());
        assertEquals(10, estudo.getWeeklyQuota());
    }

    @Test
    void removeOnlyWeeklyQuota() {
        context.getTagRepository().save(new Tag("estudo", 3, 10));

        assertTrue(new TagQuotaCommand(context, scanner("4\nestudo")).execute(new String[]{}).isSuccess());

        Tag estudo = context.getTagRepository().findByName("estudo").orElseThrow();
        assertEquals(3, estudo.getDailyQuota());
        assertNull(estudo.getWeeklyQuota());
    }

    @Test
    void zeroOrBlankRemovesQuota() {
        context.getTagRepository().save(new Tag("estudo", 3, null));
        assertTrue(new TagQuotaCommand(context, scanner("1\nestudo\n0")).execute(new String[]{}).isSuccess());
        assertNull(context.getTagRepository().findByName("estudo").orElseThrow().getDailyQuota());

        context.getTagRepository().save(new Tag("estudo", 3, null));
        assertTrue(new TagQuotaCommand(context, scanner("1\nestudo\n")).execute(new String[]{}).isSuccess());
        assertNull(context.getTagRepository().findByName("estudo").orElseThrow().getDailyQuota());
    }

    @Test
    void invalidInputsReturnFailure() {
        assertFailure("9", "Opcao invalida");
        assertFailure("1\ninexistente\n2", "Tag invalida");
        assertFailure("1\nestudo\nabc", "Cota invalida");
        assertFailure("1\nestudo\n-1", "Cota invalida");
    }

    @Test
    void quotasBlockedWhenSessionActive() {
        context.getManager().startSession(new Tag("estudo"));

        var result = new TagQuotaCommand(context, scanner("0")).execute(new String[]{});

        assertFalse(result.isSuccess());
        assertTrue(result.getError().orElseThrow().getMessage().contains("FOCO"));
    }

    @Test
    void startBlocksTagWithReachedQuota() {
        context.getTagRepository().save(new Tag("estudo", 1, 5));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));

        var result = new StartCommand(context, scanner("estudo\nclassic")).execute(new String[]{});

        assertFalse(result.isSuccess());
        assertTrue(result.getError().orElseThrow().getMessage().contains("ja foi atingida"));
        assertNull(context.getManager().getCurrentRuntime());
    }

    @Test
    void startEmptyChoiceUsesSuggestedTag() {
        context.getTagRepository().save(new Tag("estudo", 2, 10));
        context.getTagRepository().save(new Tag("codigo", null, 5));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));

        var result = new StartCommand(context, scanner("\nclassic")).execute(new String[]{});

        assertTrue(result.isSuccess());
        assertEquals("estudo", context.getManager().getCurrentRuntime().getTag().getName());
    }

    @Test
    void startExplicitTagOverridesSuggestion() {
        context.getTagRepository().save(new Tag("estudo", 2, 10));
        context.getTagRepository().save(new Tag("codigo", null, 5));
        addSession("estudo", Instant.parse("2026-12-27T08:00:00Z"));

        var result = new StartCommand(context, scanner("codigo\nclassic")).execute(new String[]{});

        assertTrue(result.isSuccess());
        assertEquals("codigo", context.getManager().getCurrentRuntime().getTag().getName());
    }

    private void assertFailure(String input, String expectedMessage) {
        var result = new TagQuotaCommand(context, scanner(input)).execute(new String[]{});
        assertFalse(result.isSuccess(), "input: " + input);
        assertTrue(result.getError().orElseThrow().getMessage().contains(expectedMessage),
                "input: " + input + " -> " + result.getError().orElseThrow().getMessage());
    }

    private void addSession(String tagName, Instant start) {
        context.getSessionRepository().save(new Session(
                UUID.randomUUID(),
                List.of(new Interval(start, start.plusSeconds(600))),
                new Tag(tagName)));
    }

    private Scanner scanner(String input) {
        return new Scanner(new ByteArrayInputStream((input + "\n").getBytes()));
    }
}
