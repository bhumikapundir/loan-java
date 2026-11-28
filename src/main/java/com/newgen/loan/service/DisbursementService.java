package com.newgen.loan.service;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.ApplicationDao;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.DisbursementDao;
import com.newgen.loan.dao.HistoryDao;
import com.newgen.loan.exception.ValidationException;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Status;
import com.newgen.loan.util.AmountFormatter;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDateTime;
import java.util.List;

public class DisbursementService {

    public record Receipt(String applicationNumber, String customerName,
                          BigDecimal amount, String reference, LocalDateTime disbursedAt) { }

    private final ApplicationDao appDao = new ApplicationDao();
    private final DisbursementDao disbDao = new DisbursementDao();
    private final HistoryDao historyDao = new HistoryDao();
    private final CustomerDao customerDao = new CustomerDao();

    private boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public Receipt disburse(int applicationId, String reference, String userCode)
            throws ValidationException, SQLException {
        if (userCode == null || userCode.isBlank()) {
            throw new ValidationException(List.of("User code is required"));
        }

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.APPROVED
                        || !a.getStatus().canMoveTo(Status.DISBURSED)) {
                    throw new ValidationException(List.of(
                            "Invalid transition: only APPROVED can be disbursed (this one is "
                                    + a.getStatus() + ")"));
                }
                Customer c = customerDao.findById(a.getCustomerId());
                if (c == null) {
                    throw new ValidationException(List.of("Customer not found for this application"));
                }

                LocalDateTime now = BusinessClock.now();
                String ref = (reference == null || reference.isBlank())
                        ? String.format("DSB%tY%<tm%<td-%05d", now, applicationId)
                        : reference.trim();
                if (ref.length() > 40) {
                    throw new ValidationException(List.of("Reference must be 40 characters or less"));
                }
                BigDecimal amount = a.getRequestedAmount();

                try {
                    disbDao.insert(conn, applicationId, ref, amount, now);
                } catch (SQLIntegrityConstraintViolationException e) {
                    throw new ValidationException(List.of(
                            "Rejected by database: duplicate reference or this application "
                                    + "is already disbursed"));
                }

                if (simulateFailure) {
                    throw new SQLException("Simulated failure after disbursement insert (rollback test)");
                }

                if (appDao.markDisbursed(conn, applicationId) != 1) {
                    throw new ValidationException(List.of("Status could not be moved to DISBURSED"));
                }
                historyDao.insert(conn, applicationId, "DISBURSE", Status.APPROVED,
                        Status.DISBURSED, userCode, now,
                        "Disbursed INR " + AmountFormatter.format(amount) + ", ref " + ref);
                conn.commit();
                return new Receipt(a.getApplicationNumber(), c.getName(), amount, ref, now);
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
}