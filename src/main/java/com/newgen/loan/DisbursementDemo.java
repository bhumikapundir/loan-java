package com.newgen.loan;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.DisbursementDao;
import com.newgen.loan.exception.ValidationException;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Product;
import com.newgen.loan.model.Status;
import com.newgen.loan.service.ApplicationService;
import com.newgen.loan.service.DisbursementService;
import com.newgen.loan.util.AmountFormatter;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;

public class DisbursementDemo {

    static final ApplicationService apps = new ApplicationService();
    static final DisbursementService disb = new DisbursementService();
    static final CustomerDao customerDao = new CustomerDao();
    static int counter = 0;

    static LoanApplication newDraft() throws Exception {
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
        return apps.createDraft(a, "CLERK01");
    }

    static LoanApplication newApproved() throws Exception {
        LoanApplication a = newDraft();
        apps.submit(a.getApplicationId(), "CLERK01");
        apps.decide(a.getApplicationId(), Status.APPROVED, "REV01", null);
        return a;
    }

    static void attempt(String label, int id, String ref) throws Exception {
        try {
            DisbursementService.Receipt r = disb.disburse(id, ref, "REV01");
            System.out.println(label + " -> DISBURSED");
            System.out.println("      Application : " + r.applicationNumber());
            System.out.println("      Customer    : " + r.customerName());
            System.out.println("      Amount      : INR " + AmountFormatter.format(r.amount()));
            System.out.println("      Reference   : " + r.reference());
            System.out.println("      Date        : " + r.disbursedAt());
        } catch (ValidationException e) {
            System.out.println(label + " -> BLOCKED " + e.getErrors());
        }
    }

    static int rows(int applicationId) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return new DisbursementDao().findByApplication(conn, applicationId) == null ? 0 : 1;
        }
    }

    public static void main(String[] args) throws Exception {
        LoanApplication a = newApproved();
        attempt("1. Disburse approved       ", a.getApplicationId(), null);
        attempt("2. Disburse same again     ", a.getApplicationId(), null);

        LoanApplication draft = newDraft();
        attempt("3. Disburse a DRAFT        ", draft.getApplicationId(), null);

        LoanApplication review = newDraft();
        apps.submit(review.getApplicationId(), "CLERK01");
        attempt("4. Disburse UNDER_REVIEW   ", review.getApplicationId(), null);

        LoanApplication b = newApproved();
        LoanApplication c = newApproved();
        attempt("5. Disburse with REF-DUP-1 ", b.getApplicationId(), "REF-DUP-1");
        attempt("6. Same reference again    ", c.getApplicationId(), "REF-DUP-1");
        System.out.println("      status of C after duplicate : "
                + apps.findById(c.getApplicationId()).getStatus());

        System.out.println();
        System.out.println("--- Rollback test ---");
        LoanApplication d = newApproved();
        disb.setSimulateFailure(true);
        try {
            disb.disburse(d.getApplicationId(), null, "REV01");
        } catch (SQLException e) {
            System.out.println("Failed on purpose: " + e.getMessage());
        }
        disb.setSimulateFailure(false);
        System.out.println("Status after failure  : " + apps.findById(d.getApplicationId()).getStatus());
        System.out.println("Disbursement rows     : " + rows(d.getApplicationId()));
        attempt("Retry without failure     ", d.getApplicationId(), null);
        System.out.println("Disbursement rows     : " + rows(d.getApplicationId()));

        System.out.println();
        System.out.println("History of first application:");
        for (var e : apps.history(a.getApplicationId())) {
            System.out.println("  " + e.action() + " : " + e.oldStatus() + " -> " + e.newStatus()
                    + " (" + e.remarks() + ")");
        }
    }
}