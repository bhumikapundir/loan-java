package com.newgen.loan.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

public class AlertDao {

    public static final String REVIEW_OVERDUE = "REVIEW_OVERDUE";

    public boolean insertIfAbsent(Connection conn, int applicationId, String alertType,
                                  LocalDateTime createdAt) throws SQLException {
        String sql = "INSERT INTO system_alerts (application_id, alert_type, created_at) "
                + "VALUES (?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, applicationId);
            ps.setString(2, alertType);
            ps.setTimestamp(3, Timestamp.valueOf(createdAt));
            ps.executeUpdate();
            return true;
        } catch (SQLIntegrityConstraintViolationException e) {
            if (e.getErrorCode() == 1062) {
                return false;
            }
            throw e;
        }
    }

    public boolean exists(Connection conn, int applicationId, String alertType) throws SQLException {
        String sql = "SELECT COUNT(*) FROM system_alerts WHERE application_id = ? AND alert_type = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, applicationId);
            ps.setString(2, alertType);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }
}