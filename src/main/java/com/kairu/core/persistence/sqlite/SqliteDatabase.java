package com.kairu.core.persistence.sqlite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public final class SqliteDatabase {

    private final String url;

    public SqliteDatabase(Path dbFile) {
        try {
            Files.createDirectories(dbFile.getParent());
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao criar diretorio do DB: " + dbFile, e);
        }
        this.url = "jdbc:sqlite:" + dbFile.toAbsolutePath();
        initSchema();
    }

    public Connection connect() throws SQLException {
        Connection conn = DriverManager.getConnection(url);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 3000");
        }
        return conn;
    }

    private void initSchema() {
        try (Connection conn = connect(); Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS config (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            st.execute("""
                CREATE TABLE IF NOT EXISTS tags (
                  id TEXT PRIMARY KEY,
                  name TEXT NOT NULL UNIQUE,
                  daily_quota INTEGER,
                  weekly_quota INTEGER
                )
                """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS sessions (
                  id TEXT PRIMARY KEY,
                  tag_id TEXT REFERENCES tags(id) ON DELETE SET NULL,
                  tag_name TEXT NOT NULL,
                  mode TEXT NOT NULL,
                  started_at TEXT NOT NULL,
                  ended_at TEXT NOT NULL,
                  total_seconds INTEGER NOT NULL
                )
                """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS session_intervals (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  session_id TEXT NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
                  start_at TEXT NOT NULL,
                  end_at TEXT NOT NULL
                )
                """);
            st.execute("CREATE INDEX IF NOT EXISTS idx_sessions_started_at ON sessions(started_at)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_sessions_tag_name ON sessions(tag_name)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_intervals_session_id ON session_intervals(session_id)");
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao inicializar schema SQLite", e);
        }
    }
}
