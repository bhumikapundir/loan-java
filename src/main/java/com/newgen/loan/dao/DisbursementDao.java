package com.newgen.loan.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

public class DisbursementDao {

    public record Row(String reference, BigDecimal amount, LocalDateTime disbursedAt) { }

    public void insert(Connection conn, int applicationId, String reference,
                       BigDecimal amount, LocalDateTime disbursedAt) throws SQLException {
        String sql = "INSERT INTO disbursement (application_id, reference, amount, disbursed_at) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, applicationId);
            ps.setString(2, reference);
            ps.setBigDecimal(3, amount);
            ps.setTimestamp(4, Timestamp.valueOf(disbursedAt));
            ps.executeUpdate();
        }
    }

    public Row findByApplication(Connection conn, int applicationId) throws SQLException {
        String sql = "SELECT reference, amount, disbursed_at FROM disbursement WHERE application_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, applicationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Row(rs.getString("reference"), rs.getBigDecimal("amount"),
                        rs.getTimestamp("disbursed_at").toLocalDateTime());
            }
        }
    }
}