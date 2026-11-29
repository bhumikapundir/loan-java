package com.newgen.loan;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.AlertDao;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Product;
import com.newgen.loan.service.ApplicationService;
import com.newgen.loan.utility.OverdueReviewUtility;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;

public class OverdueDemo {

    static final ApplicationService apps = new ApplicationService();
    static final CustomerDao customerDao = new CustomerDao();
    static final AlertDao alertDao = new AlertDao();
    static int counter = 0;

    static void backdate(int applicationId, int daysAgo) throws SQLException {
        String sql = "UPDATE loan_application SET submitted_at = ? WHERE application_id = ?";
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(BusinessClock.now().minusDays(daysAgo)));
            ps.setInt(2, applicationId);
            ps.executeUpdate();
        }
    }

    static LoanApplication newSubmitted(int daysAgo) throws Exception {
        counter++;
        String mobile = String.format("9%09d",
                Math.floorMod(System.nanoTime() + counter, 1_000_000_000L));
        Customer c = new Customer("Test Customer " + counter,
                BusinessClock.today().minusYears(30), mobile, "Test address", "KYC");
        customerDao.save(c);

        LoanApplication a = new LoanApplication();
        a.setCustomerId(c.getCustomerId());
        a.setProduct(Product.PERSONAL);
        a.setBranchCode("BR001");
        a.setBranchName("Meerut Main");
        a.setRequestedAmount(new BigDecimal("100000"));
        a.setTenureMonths(12);
        a.setMonthlyIncome(new BigDecimal("30000"));
        a.setExistingMonthlyObligations(new BigDecimal("5000"));
        apps.createDraft(a, "CLERK01");
        apps.submit(a.getApplicationId(), "CLERK01");
        backdate(a.getApplicationId(), daysAgo);
        return a;
    }

    static boolean hasAlert(LoanApplication a) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return alertDao.exists(conn, a.getApplicationId(), AlertDao.REVIEW_OVERDUE);
        }
    }

    public static void main(String[] args) throws Exception {
        LoanApplication today0 = newSubmitted(0);
        LoanApplication days2 = newSubmitted(2);
        LoanApplication days3 = newSubmitted(3);

        OverdueReviewUtility utility = new OverdueReviewUtility();
        OverdueReviewUtility.Result last = null;
        for (int run = 1; run <= 2; run++) {
            last = utility.runOnce();
            System.out.println("Run " + run + ": pending=" + last.pending()
                    + ", overdue=" + last.overdue()
                    + ", new alerts=" + last.newAlerts());
        }

        System.out.println();
        System.out.println("Alert for 0-day application : " + hasAlert(today0));
        System.out.println("Alert for 2-day application : " + hasAlert(days2));
        System.out.println("Alert for 3-day application : " + hasAlert(days3));

        System.out.println();
        System.out.println("CSV file: " + last.csvFile().toAbsolutePath());
        System.out.println(Files.readString(last.csvFile()));
    }
}