package com.kairu.core.Statistics;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.kairu.core.session.Session;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.Tag;
import com.kairu.core.session.TagRepository;
import com.kairu.core.time.Clock;

public final class TagQuotaService {

    public record TagQuotaStatus(
            String tag,
            Integer dailyQuota, int dailyDone,
            Integer weeklyQuota, int weeklyDone) {

        public boolean isBlocked() {
            return (dailyQuota != null && dailyDone >= dailyQuota)
                    || (weeklyQuota != null && weeklyDone >= weeklyQuota);
        }

        public boolean hasPending() {
            return (dailyQuota != null || weeklyQuota != null) && !isBlocked();
        }

        public int dailyRemaining() {
            return dailyQuota == null ? 0 : Math.max(0, dailyQuota - dailyDone);
        }

        public int weeklyRemaining() {
            return weeklyQuota == null ? 0 : Math.max(0, weeklyQuota - weeklyDone);
        }
    }

    private final TagRepository tagRepository;
    private final SessionRepository sessionRepository;
    private final Clock clock;

    public TagQuotaService(TagRepository tagRepository, SessionRepository sessionRepository, Clock clock) {
        this.tagRepository = tagRepository;
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    public List<TagQuotaStatus> getStatus() {
        Map<String, Integer> daily = new HashMap<>();
        Map<String, Integer> weekly = new HashMap<>();
        LocalDate today = clock.today();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);

        for (Session session : sessionRepository.findAll()) {
            LocalDate date = session.getStartedAt().atZone(clock.getZoneId()).toLocalDate();
            String tagName = session.getTag().getName();
            if (date.equals(today)) {
                daily.merge(tagName, 1, Integer::sum);
            }
            if (!date.isBefore(monday) && !date.isAfter(sunday)) {
                weekly.merge(tagName, 1, Integer::sum);
            }
        }

        return tagRepository.findAll().stream()
                .filter(Tag::hasQuota)
                .map(tag -> new TagQuotaStatus(
                        tag.getName(),
                        tag.getDailyQuota(), daily.getOrDefault(tag.getName(), 0),
                        tag.getWeeklyQuota(), weekly.getOrDefault(tag.getName(), 0)))
                .sorted(Comparator.comparing(TagQuotaStatus::tag))
                .toList();
    }

    public boolean isBlocked(Tag tag) {
        return statusFor(tag).map(TagQuotaStatus::isBlocked).orElse(false);
    }

    public boolean hasPending(Tag tag) {
        return statusFor(tag).map(TagQuotaStatus::hasPending).orElse(false);
    }

    public Optional<TagQuotaStatus> suggestNext() {
        return getStatus().stream()
                .filter(TagQuotaStatus::hasPending)
                .sorted(Comparator
                        .comparing((TagQuotaStatus s) -> s.dailyQuota() != null && s.dailyDone() < s.dailyQuota() ? 0 : 1)
                        .thenComparing(Comparator.comparingInt(TagQuotaStatus::dailyRemaining).reversed())
                        .thenComparing(Comparator.comparingInt(TagQuotaStatus::weeklyRemaining).reversed())
                        .thenComparing(TagQuotaStatus::tag))
                .findFirst();
    }

    private Optional<TagQuotaStatus> statusFor(Tag tag) {
        if (tag == null) {
            return Optional.empty();
        }
        return getStatus().stream()
                .filter(status -> status.tag().equals(tag.getName()))
                .findFirst();
    }
}
