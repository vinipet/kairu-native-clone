package com.kairu.core.session;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class TagService {

    private final TagRepository repository;

    public TagService(TagRepository repository) {
        this.repository = repository;
    }

    public List<Tag> listAll() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(Tag::getName))
                .toList();
    }

    public Optional<Tag> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return repository.findByName(normalize(name));
    }

    public Tag create(String name) {
        Tag tag = new Tag(requireName(name));
        repository.save(tag);
        return tag;
    }

    public Tag delete(String name) {
        Tag tag = find(name).orElseThrow(() -> new IllegalArgumentException("Tag invalida."));
        repository.deleteByName(tag.getName());
        return tag;
    }

    public Tag setDailyQuota(String name, Integer quota) {
        Tag tag = find(name).orElseThrow(() -> new IllegalArgumentException("Tag invalida."));
        Tag updated = new Tag(tag.getName(), quota, tag.getWeeklyQuota());
        repository.save(updated);
        return updated;
    }

    public Tag setWeeklyQuota(String name, Integer quota) {
        Tag tag = find(name).orElseThrow(() -> new IllegalArgumentException("Tag invalida."));
        Tag updated = new Tag(tag.getName(), tag.getDailyQuota(), quota);
        repository.save(updated);
        return updated;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nome invalido.");
        }
        return normalize(name);
    }

    private static String normalize(String name) {
        return name.toLowerCase().trim();
    }
}
