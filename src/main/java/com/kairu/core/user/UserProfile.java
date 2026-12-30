package com.kairu.core.user;

import java.time.Instant;
import java.util.Objects;

public record UserProfile(String id, String name, Instant createdAt) {
    public UserProfile {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id invalido");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name invalido");
        Objects.requireNonNull(createdAt, "createdAt invalido");
    }
}
