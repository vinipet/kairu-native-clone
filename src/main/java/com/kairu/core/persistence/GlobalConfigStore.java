package com.kairu.core.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class GlobalConfigStore {

    private final Path file;

    public GlobalConfigStore(Path file) {
        this.file = file;
    }

    public String getOrCreateActiveUserId() {
        Map<String, String> values = read();
        String active = values.get("active_user");
        if (active != null && !active.isBlank()) {
            return active.trim();
        }
        String id = UUID.randomUUID().toString();
        values.put("active_user", id);
        write(values);
        return id;
    }

    public Map<String, String> read() {
        Map<String, String> values = new LinkedHashMap<>();
        if (!Files.exists(file)) return values;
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
            System.err.printf("Aviso: erro ao ler global config (%s)%n", e.getMessage());
        }
        return values;
    }

    public void write(Map<String, String> values) {
        StringBuilder sb = new StringBuilder();
        sb.append("# kairu global config (local)\n");
        sb.append("# active_user seleciona o perfil local ativo\n");
        for (var e : values.entrySet()) {
            sb.append(e.getKey()).append(" = ").append(e.getValue()).append("\n");
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao salvar global config", e);
        }
    }
}
