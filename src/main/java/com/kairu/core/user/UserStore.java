package com.kairu.core.user;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.kairu.core.config.UserConfig;
import com.kairu.core.persistence.GlobalConfigStore;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.persistence.sqlite.SqliteConfigRepository;
import com.kairu.core.persistence.sqlite.SqliteDatabase;

public final class UserStore {

    private final GlobalConfigStore global;
    private final Path usersDir;

    public UserStore() {
        this(new GlobalConfigStore(PersistencePaths.globalConfigFile()));
    }

    public UserStore(GlobalConfigStore global) {
        this(global, null);
    }

    public UserStore(GlobalConfigStore global, Path usersDir) {
        this.global = global;
        this.usersDir = usersDir;
    }

    public UserProfile getOrCreateActiveUser() {
        String id = global.getOrCreateActiveUserId();
        return findById(id).orElseGet(() -> createProfile(id, "local", Instant.now()));
    }

    public UserProfile getActiveUser() {
        return getOrCreateActiveUser();
    }

    public Optional<UserProfile> findById(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        Path profile = profileFile(id);
        if (!Files.exists(profile)) {
            // compat: DB existe mas profile não (migração antiga)
            if (Files.exists(usersDir().resolve(id).resolve("kairu.db"))) {
                return Optional.of(createProfile(id, "local", Instant.now()));
            }
            return Optional.empty();
        }
        return Optional.of(readProfile(profile, id));
    }

    public List<UserProfile> listUsers() {
        List<UserProfile> users = new ArrayList<>();
        if (Files.exists(usersDir())) {
            try {
                try (var stream = Files.list(usersDir())) {
                    stream.filter(Files::isDirectory).forEach(dir -> {
                        String id = dir.getFileName().toString();
                        findById(id).ifPresent(users::add);
                    });
                }
            } catch (IOException e) {
                throw new IllegalStateException("Erro ao listar usuarios", e);
            }
        }
        // garante que o ativo existe
        UserProfile active = getOrCreateActiveUser();
        if (users.stream().noneMatch(u -> u.id().equals(active.id()))) {
            users.add(active);
        }
        users.sort(Comparator.comparing(UserProfile::name).thenComparing(UserProfile::id));
        return users;
    }

    public UserProfile createUser(String name) {
        String normalized = normalizeName(name);
        if (listUsers().stream().anyMatch(u -> u.name().equalsIgnoreCase(normalized))) {
            throw new IllegalArgumentException("Usuario ja existe.");
        }
        String id = UUID.randomUUID().toString();
        UserProfile profile = createProfile(id, normalized, Instant.now());
        // inicializa DB/schema + config default
        SqliteDatabase db = new SqliteDatabase(usersDir().resolve(id).resolve("kairu.db"));
        new SqliteConfigRepository(db).save(UserConfig.defaults(PersistencePaths.configDir()));
        return profile;
    }

    public UserProfile switchActiveUser(String userId) {
        UserProfile target = findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario invalido."));
        Map<String, String> values = global.read();
        values.put("active_user", target.id());
        global.write(values);
        return target;
    }

    public UserProfile renameUser(String userId, String newName) {
        UserProfile existing = findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario invalido."));
        String normalized = normalizeName(newName);
        if (listUsers().stream().anyMatch(u -> !u.id().equals(existing.id()) && u.name().equalsIgnoreCase(normalized))) {
            throw new IllegalArgumentException("Usuario ja existe.");
        }
        UserProfile updated = new UserProfile(existing.id(), normalized, existing.createdAt());
        writeProfile(updated);
        return updated;
    }

    public void deleteUser(String userId) {
        UserProfile target = findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario invalido."));
        UserProfile active = getActiveUser();
        if (active.id().equals(target.id())) {
            throw new IllegalArgumentException("Nao pode excluir o usuario ativo.");
        }
        try {
            Path dir = usersDir().resolve(target.id());
            if (Files.exists(dir)) {
                try (var stream = Files.walk(dir)) {
                    stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException e) { throw new RuntimeException(e); }
                    });
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao excluir usuario", e);
        }
    }

    private UserProfile createProfile(String id, String name, Instant createdAt) {
        UserProfile profile = new UserProfile(id, name, createdAt);
        writeProfile(profile);
        return profile;
    }

    private static UserProfile readProfile(Path file, String fallbackId) {
        Map<String, String> values = readKeyValue(file);
        String id = values.getOrDefault("id", fallbackId);
        String name = values.getOrDefault("name", "local");
        Instant createdAt;
        try {
            createdAt = Instant.parse(values.getOrDefault("created_at", Instant.now().toString()));
        } catch (Exception e) {
            createdAt = Instant.now();
        }
        return new UserProfile(id, name, createdAt);
    }

    private void writeProfile(UserProfile profile) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("id", profile.id());
        values.put("name", profile.name());
        values.put("created_at", profile.createdAt().toString());
        Path file = profileFile(profile.id());
        StringBuilder sb = new StringBuilder();
        sb.append("# kairu local user profile\n");
        for (var e : values.entrySet()) sb.append(e.getKey()).append(" = ").append(e.getValue()).append("\n");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao salvar profile do usuario", e);
        }
    }

    private static Map<String, String> readKeyValue(Path file) {
        Map<String, String> values = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(file)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int sep = trimmed.indexOf('=');
                if (sep < 0) continue;
                String key = trimmed.substring(0, sep).trim();
                String value = trimmed.substring(sep + 1).trim();
                if (!key.isEmpty()) values.put(key, value);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao ler profile do usuario", e);
        }
        return values;
    }

    private Path profileFile(String userId) {
        return usersDir().resolve(userId).resolve("profile");
    }

    private Path usersDir() {
        return usersDir != null ? usersDir : PersistencePaths.usersDir(global.getOrCreateDataDir());
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Nome invalido.");
        return name.trim();
    }
}
