package com.newgen.loan.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

public class UtilityRunDao {

    public int start(Connection conn, LocalDateTime startedAt) throws SQLException {
        String sql = "INSERT INTO utility_run (started_at, result) VALUES (?, 'RUNNING')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setTimestamp(1, Timestamp.valueOf(startedAt));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }
        throw new SQLException("utility_run insert did not return an id");
    }

    public void finish(Connection conn, int runId, LocalDateTime completedAt, String result,
                       int processed, int alerts, String error) throws SQLException {
        String sql = "UPDATE utility_run SET completed_at = ?, result = ?, "
                + "applications_processed = ?, alerts_created = ?, error_message = ? "
                + "WHERE run_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(completedAt));
            ps.setString(2, result);
            ps.setInt(3, processed);
            ps.setInt(4, alerts);
            ps.setString(5, error == null ? null
                    : (error.length() > 500 ? error.substring(0, 500) : error));
            ps.setInt(6, runId);
            ps.executeUpdate();
        }
    }
}
