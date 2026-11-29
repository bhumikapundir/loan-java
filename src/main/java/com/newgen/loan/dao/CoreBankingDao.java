package com.newgen.loan.dao;

import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

public class CoreBankingDao {

    public boolean existsForApplication(Connection conn, int applicationId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ng_core_banking WHERE application_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, applicationId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    public void insert(Connection conn, LoanApplication a, Customer c,
                       BigDecimal disbursedAmount, LocalDateTime disbursedAt) throws SQLException {
        String sql = "INSERT INTO ng_core_banking (application_id, customer_id, customer_name, "
                + "address, dob, kyc_details, approved_amount, disbursed_amount, disbursed_date) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, a.getApplicationId());
            ps.setInt(2, c.getCustomerId());
            ps.setString(3, c.getName());
            ps.setString(4, c.getAddress());
            ps.setDate(5, Date.valueOf(c.getDateOfBirth()));
            ps.setString(6, c.getKycDetails());
            ps.setBigDecimal(7, a.getRequestedAmount());
            ps.setBigDecimal(8, disbursedAmount);
            ps.setTimestamp(9, Timestamp.valueOf(disbursedAt));
            ps.executeUpdate();
        }
    }
}