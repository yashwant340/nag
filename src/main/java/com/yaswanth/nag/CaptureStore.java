package com.yaswanth.nag;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Keeps every capture in Postgres. */
@Component
public class CaptureStore {
    private static final int LIST_LIMIT = 200;

    private final JdbcClient jdbc;

    public CaptureStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Capture add(String text, String source) {
        return jdbc.sql("""
                        INSERT INTO captures (text, source) VALUES (:text, :source)
                        RETURNING id, text, source, received_at
                        """)
                .param("text", text)
                .param("source", source)
                .query(CaptureStore::toCapture)
                .single();
    }

    /** Newest first, at most 200. */
    public List<Capture> latest() {
        return jdbc.sql("SELECT id, text, source, received_at FROM captures ORDER BY id DESC LIMIT :limit")
                .param("limit", LIST_LIMIT)
                .query(CaptureStore::toCapture)
                .list();
    }

    private static Capture toCapture(ResultSet row, int rowNumber) throws SQLException {
        return new Capture(row.getLong("id"), row.getString("text"), row.getString("source"),
                row.getObject("received_at", OffsetDateTime.class).toInstant());
    }
}
