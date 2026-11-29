package com.newgen.loan.utility;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.ApplicationDao;
import com.newgen.loan.dao.CoreBankingDao;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.DisbursementDao;
import com.newgen.loan.dao.HistoryDao;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Status;

public class CoreDataPush {

    public record Result(int found, int pushed, int failed) {
    }

    private final ApplicationDao appDao = new ApplicationDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final DisbursementDao disbDao = new DisbursementDao();
    private final CoreBankingDao coreDao = new CoreBankingDao();
    private final HistoryDao historyDao = new HistoryDao();

    private boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public Result pushPending() throws SQLException {
        synchronized (CoreDataPush.class) {
            List<LoanApplication> pending;
            try (Connection conn = DbConnection.getConnection()) {
                pending = appDao.findByStatus(conn, Status.DISBURSED);
            }
            int pushed = 0;
            int failed = 0;
            for (LoanApplication a : pending) {
                try {
                    if (pushOne(a.getApplicationId())) {
                        pushed++;
                    }
                } catch (Exception e) {
                    failed++;
                    System.out.println("[CorePush] Failed for application "
                            + a.getApplicationNumber() + ": " + e.getMessage());
                }
            }
            return new Result(pending.size(), pushed, failed);
        }
    }

    private boolean pushOne(int applicationId) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findByIdForUpdate(conn, applicationId);
                if (a == null || a.getStatus() != Status.DISBURSED) {
                    conn.rollback();
                    return false;
                }
                Customer c = customerDao.findById(a.getCustomerId());
                DisbursementDao.Row d = disbDao.findByApplication(conn, applicationId);
                if (c == null || d == null) {
                    throw new SQLException("Customer or disbursement data missing for application "
                            + a.getApplicationNumber());
                }

                if (!coreDao.existsForApplication(conn, applicationId)) {
                    coreDao.insert(conn, a, c, d.amount(), d.disbursedAt());
                }
                if (simulateFailure) {
                    throw new SQLException("Simulated failure after core insert (rollback test)");
                }
                if (appDao.markExit(conn, applicationId) != 1) {
                    throw new SQLException("Could not move application to EXIT");
                }
                historyDao.insert(conn, applicationId, "CORE_PUSH", Status.DISBURSED,
                        Status.EXIT, "SYSTEM", BusinessClock.now(),
                        "Pushed to NG_CORE_BANKING");
                conn.commit();
                return true;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
}
