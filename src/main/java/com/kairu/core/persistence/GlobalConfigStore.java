package com.kairu.core.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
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

    public Path getOrCreateDataDir() {
        Map<String, String> values = read();
        String configured = values.get("data_dir");
        if (configured != null && !configured.isBlank()) {
            try {
                return Path.of(configured.trim());
            } catch (InvalidPathException e) {
                System.err.printf("Aviso: data_dir invalido ('%s'); usando padrao%n", configured);
            }
        }
        Path defaultDir = PersistencePaths.dataDir();
        values.put("data_dir", defaultDir.toString());
        write(values);
        return defaultDir;
    }

    public Path updateDataDir(String dataDir) {
        if (dataDir == null || dataDir.isBlank()) {
            throw new IllegalArgumentException("dataDir invalido");
        }
        Path path;
        try {
            path = Path.of(dataDir.trim());
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("dataDir invalido", e);
        }
        Map<String, String> values = read();
        values.put("data_dir", path.toString());
        write(values);
        return path;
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
        sb.append("# data_dir e a pasta raiz dos perfis locais (<data_dir>/users/<userId>/kairu.db)\n");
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
