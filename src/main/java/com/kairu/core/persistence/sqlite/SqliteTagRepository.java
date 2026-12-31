package com.kairu.core.persistence.sqlite;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.kairu.core.session.Tag;
import com.kairu.core.session.TagRepository;

public final class SqliteTagRepository implements TagRepository {

    private final SqliteDatabase db;

    public SqliteTagRepository(SqliteDatabase db) {
        this.db = db;
    }

    @Override
    public void save(Tag tag) {
        if (tag == null || tag.getName() == null || tag.getName().isBlank()) {
            throw new IllegalArgumentException("tag invalida");
        }
        String name = tag.getName().toLowerCase().trim();
        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try {
                String existingId = findIdByName(conn, name);
                if (existingId == null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO tags(id, name, daily_quota, weekly_quota) VALUES(?, ?, ?, ?)")) {
                        ps.setString(1, UUID.randomUUID().toString());
                        ps.setString(2, name);
                        setNullableInt(ps, 3, tag.getDailyQuota());
                        setNullableInt(ps, 4, tag.getWeeklyQuota());
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE tags SET daily_quota = ?, weekly_quota = ? WHERE id = ?")) {
                        setNullableInt(ps, 1, tag.getDailyQuota());
                        setNullableInt(ps, 2, tag.getWeeklyQuota());
                        ps.setString(3, existingId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao salvar tag", e);
        }
    }

    @Override
    public Optional<Tag> findByName(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT name, daily_quota, weekly_quota FROM tags WHERE name = ?")) {
            ps.setString(1, name.toLowerCase().trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao buscar tag", e);
        }
    }

    @Override
    public Set<Tag> findAll() {
        Set<Tag> out = new HashSet<>();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT name, daily_quota, weekly_quota FROM tags");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(map(rs));
            return out;
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao listar tags", e);
        }
    }

    @Override
    public void deleteByName(String name) {
        if (name == null || name.isBlank()) return;
        String normalized = name.toLowerCase().trim();
        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try {
                // garante compatibilidade com DBs criados antes de ON DELETE SET NULL
                try (PreparedStatement unlink = conn.prepareStatement(
                        "UPDATE sessions SET tag_id = NULL WHERE tag_id IN (SELECT id FROM tags WHERE name = ?)")) {
                    unlink.setString(1, normalized);
                    unlink.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM tags WHERE name = ?")) {
                    ps.setString(1, normalized);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao deletar tag", e);
        }
    }

    public Optional<String> findIdByName(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        try (Connection conn = db.connect()) {
            return Optional.ofNullable(findIdByName(conn, name.toLowerCase().trim()));
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao buscar id da tag", e);
        }
    }

    private static String findIdByName(Connection conn, String normalizedName) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM tags WHERE name = ?")) {
            ps.setString(1, normalizedName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("id");
                return null;
            }
        }
    }

    private static Tag map(ResultSet rs) throws SQLException {
        return new Tag(
                rs.getString("name"),
                getNullableInt(rs, "daily_quota"),
                getNullableInt(rs, "weekly_quota"));
    }

    private static void setNullableInt(PreparedStatement ps, int idx, Integer value) throws SQLException {
        if (value == null) ps.setNull(idx, java.sql.Types.INTEGER);
        else ps.setInt(idx, value);
    }

    private static Integer getNullableInt(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }
}
