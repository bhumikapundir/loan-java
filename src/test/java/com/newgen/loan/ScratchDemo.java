package com.newgen.loan;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.ReportDao;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Product;
import com.newgen.loan.model.Status;
import com.newgen.loan.service.ApplicationService;
import com.newgen.loan.service.DisbursementService;
import com.newgen.loan.util.TablePrinter;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

public class ScratchDemo {

    static final ApplicationService apps = new ApplicationService();
    static final DisbursementService disb = new DisbursementService();
    static final CustomerDao customerDao = new CustomerDao();
    static int counter = 0;

    static int newCustomer() throws SQLException {
        counter++;
        String mobile = String.format("9%09d",
                Math.floorMod(System.nanoTime() + counter, 1_000_000_000L));
        Customer c = new Customer("Test Customer R" + counter,
                BusinessClock.today().minusYears(30), mobile, "Test address", "KYC");
        customerDao.save(c);
        return c.getCustomerId();
    }

    static LoanApplication draftFor(int customerId, Product product, String amount,
                                    int tenure, String income, String obligations,
                                    String branchCode, String branchName) throws Exception {
        LoanApplication a = new LoanApplication();
        a.setCustomerId(customerId);
        a.setProduct(product);
        a.setBranchCode(branchCode);
        a.setBranchName(branchName);
        a.setRequestedAmount(new BigDecimal(amount));
        a.setTenureMonths(tenure);
        a.setMonthlyIncome(new BigDecimal(income));
        a.setExistingMonthlyObligations(new BigDecimal(obligations));
        return apps.createDraft(a, "CLERK01");
    }

    static void backdate(int applicationId, int daysAgo) throws SQLException {
        String sql = "UPDATE loan_application SET submitted_at = ? WHERE application_id = ?";
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(BusinessClock.now().minusDays(daysAgo)));
            ps.setInt(2, applicationId);
            ps.executeUpdate();
        }
    }

    static void show(String title, ReportDao.Table table) {
        System.out.println();
        System.out.println("=== " + title + " ===");
        TablePrinter.print(table);
    }

    public static void main(String[] args) throws Exception {
        LoanApplication a1 = draftFor(newCustomer(), Product.PERSONAL, "100000", 12,
                "30000", "5000", "BR001", "Meerut Main");
        apps.submit(a1.getApplicationId(), "CLERK01");
        apps.decide(a1.getApplicationId(), Status.CREDIT_APPROVAL, "REV01", null);
        apps.creditDecide(a1.getApplicationId(), Status.APPROVED, "CR01", null);
        disb.disburse(a1.getApplicationId(), null, "REV01");

        LoanApplication a2 = draftFor(newCustomer(), Product.PERSONAL, "100000", 12,
                "30000", "5000", "BR001", "Meerut Main");
        apps.submit(a2.getApplicationId(), "CLERK01");
        backdate(a2.getApplicationId(), 3);

        int repeatCustomer = newCustomer();
        LoanApplication a3 = draftFor(repeatCustomer, Product.PERSONAL, "100000", 12,
                "30000", "5000", "BR001", "Meerut Main");
        apps.submit(a3.getApplicationId(), "CLERK01");
        apps.decide(a3.getApplicationId(), Status.REJECTED, "REV01", "Weak documents");
        draftFor(repeatCustomer, Product.PERSONAL, "100000", 12,
                "30000", "5000", "BR001", "Meerut Main");

        draftFor(newCustomer(), Product.EDUCATION, "200000", 24,
                "40000", "0", "BR002", "Dehradun Branch");

        ReportDao r = new ReportDao();
        LocalDate today = BusinessClock.today();

        show("R1 all applications", r.run("R1_APPLICATION_REGISTER", "", "", "", ""));
        show("R1 PERSONAL + UNDER_REVIEW",
                r.run("R1_APPLICATION_REGISTER", "PERSONAL", "PERSONAL",
                        "UNDER_REVIEW", "UNDER_REVIEW"));
        show("R2 by product and status", r.run("R2A_PIPELINE_BY_PRODUCT_STATUS"));
        show("R2 by branch and product", r.run("R2B_PIPELINE_BY_BRANCH_PRODUCT"));
        show("R3 daily", r.run("R3A_DISBURSEMENT_DAILY", today, today));
        show("R3 monthly", r.run("R3B_DISBURSEMENT_MONTHLY", today, today));
        show("R3 quarterly", r.run("R3C_DISBURSEMENT_QUARTERLY", today, today));
        show("R3 branch-wise", r.run("R3D_DISBURSEMENT_BY_BRANCH", today, today));
        show("R4 overdue reviews", r.run("R4_OVERDUE_REVIEWS", today, today, 2));
        show("R5 customers without disbursement", r.run("R5_CUSTOMERS_WITHOUT_DISBURSEMENT"));
        show("R6 repeat applicants", r.run("R6_REPEAT_APPLICANTS"));
    }
}