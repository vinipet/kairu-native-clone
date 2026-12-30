package com.kairu.core.persistence.sqlite;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.kairu.core.session.Session;
import com.kairu.core.session.SessionRepository;
import com.kairu.core.session.Tag;
import com.kairu.core.time.Interval;

public final class SqliteSessionRepository implements SessionRepository {

    private final SqliteDatabase db;

    public SqliteSessionRepository(SqliteDatabase db) {
        this.db = db;
    }

    @Override
    public void save(Session session) {
        if (session == null) throw new IllegalArgumentException("session nao pode ser nula");
        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try {
                String tagId = findTagId(conn, session.getTag().getName());
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO sessions(id, tag_id, tag_name, mode, started_at, ended_at, total_seconds) VALUES(?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, session.sessionId.toString());
                    ps.setString(2, tagId);
                    ps.setString(3, session.getTag().getName());
                    ps.setString(4, "classic");
                    ps.setString(5, session.getStartedAt().toString());
                    ps.setString(6, session.getEndedAt().toString());
                    ps.setLong(7, session.getTotalDuration().getSeconds());
                    ps.executeUpdate();
                }

                try (PreparedStatement del = conn.prepareStatement("DELETE FROM session_intervals WHERE session_id = ?")) {
                    del.setString(1, session.sessionId.toString());
                    del.executeUpdate();
                }
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO session_intervals(session_id, start_at, end_at) VALUES(?, ?, ?)")) {
                    for (Interval interval : session.getIntervals()) {
                        ins.setString(1, session.sessionId.toString());
                        ins.setString(2, interval.start.toString());
                        ins.setString(3, interval.end.toString());
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao salvar sessao", e);
        }
    }

    @Override
    public Optional<Session> findById(UUID sessionId) {
        if (sessionId == null) return Optional.empty();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id, tag_name FROM sessions WHERE id = ?")) {
            ps.setString(1, sessionId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                String id = rs.getString("id");
                String tagName = rs.getString("tag_name");
                List<Interval> intervals = loadIntervals(conn, id);
                if (intervals.isEmpty()) return Optional.empty();
                return Optional.of(new Session(UUID.fromString(id), intervals, new Tag(tagName)));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao buscar sessao", e);
        }
    }

    @Override
    public List<Session> findAll() {
        List<Session> out = new ArrayList<>();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id, tag_name, started_at FROM sessions ORDER BY started_at ASC")) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("id");
                    String tagName = rs.getString("tag_name");
                    List<Interval> intervals = loadIntervals(conn, id);
                    if (intervals.isEmpty()) continue;
                    out.add(new Session(UUID.fromString(id), intervals, new Tag(tagName)));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao listar sessoes", e);
        }
    }

    private static List<Interval> loadIntervals(Connection conn, String sessionId) throws SQLException {
        List<Interval> intervals = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT start_at, end_at FROM session_intervals WHERE session_id = ? ORDER BY id ASC")) {
            ps.setString(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    intervals.add(new Interval(Instant.parse(rs.getString("start_at")), Instant.parse(rs.getString("end_at"))));
                }
            }
        }
        return intervals;
    }

    private static String findTagId(Connection conn, String tagName) throws SQLException {
        if (tagName == null) return null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM tags WHERE name = ?")) {
            ps.setString(1, tagName.toLowerCase().trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString("id");
                return null;
            }
        }
    }
}
