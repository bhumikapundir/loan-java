package com.newgen.loan.console;

import com.newgen.loan.config.DbConnection;
import com.newgen.loan.dao.DisbursementDao;
import com.newgen.loan.exception.ValidationException;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Status;
import com.newgen.loan.service.ApplicationService;
import com.newgen.loan.service.DisbursementService;
import com.newgen.loan.util.AmountFormatter;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;

public class ReviewMenu {

    private final Scanner in;
    private final ApplicationService apps = new ApplicationService();
    private final DisbursementService disb = new DisbursementService();

    public ReviewMenu(Scanner in) {
        this.in = in;
    }

    public void run() {
        System.out.print("Enter your user code (for example REV01): ");
        String user = in.nextLine().trim();
        if (user.isEmpty()) {
            System.out.println("User code is required.");
            return;
        }

        while (true) {
            System.out.println();
            System.out.println("===== REVIEW, FORM AND DISBURSEMENT (user " + user + ") =====");
            System.out.println("1. Reviewer: approve (send to credit approval)");
            System.out.println("2. Reviewer: reject");
            System.out.println("3. Credit approval: approve");
            System.out.println("4. Credit approval: reject");
            System.out.println("5. Generate Application Form");
            System.out.println("6. Disburse an application");
            System.out.println("7. View application details and history");
            System.out.println("0. Back");
            System.out.print("Choose: ");
            String choice = in.nextLine().trim();

            try {
                switch (choice) {
                    case "1": approve(user); break;
                    case "2": reject(user); break;
                    case "3": creditApprove(user); break;
                    case "4": creditReject(user); break;
                    case "5": form(user); break;
                    case "6": disburse(user); break;
                    case "7": details(); break;
                    case "0": return;
                    default: System.out.println("Invalid choice, please try again.");
                }
            } catch (ValidationException e) {
                System.out.println("NOT DONE:");
                for (String error : e.getErrors()) {
                    System.out.println("  - " + error);
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }

    private LoanApplication load() throws SQLException {
        System.out.print("Application number: ");
        String number = in.nextLine().trim();
        LoanApplication a = apps.findByNumber(number);
        if (a == null) {
            System.out.println("No application found with number " + number);
        }
        return a;
    }

    private void approve(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        LoanApplication r = apps.decide(a.getApplicationId(), Status.CREDIT_APPROVAL, user, null);
        System.out.println("Status is now " + r.getStatus() + " (amount "
                + AmountFormatter.format(r.getRequestedAmount()) + ", tenure "
                + r.getTenureMonths() + " months unchanged)");
    }

    private void reject(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        System.out.print("Rejection reason: ");
        String reason = in.nextLine().trim();
        LoanApplication r = apps.decide(a.getApplicationId(), Status.REJECTED, user, reason);
        System.out.println("Status is now " + r.getStatus() + ". Reason: " + r.getDecisionReason());
    }

    private void creditApprove(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        LoanApplication r = apps.creditDecide(a.getApplicationId(), Status.APPROVED, user, null);
        System.out.println("Status is now " + r.getStatus() + " (amount "
                + AmountFormatter.format(r.getRequestedAmount()) + ", tenure "
                + r.getTenureMonths() + " months unchanged)");
    }

    private void creditReject(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        System.out.print("Rejection reason: ");
        String reason = in.nextLine().trim();
        LoanApplication r = apps.creditDecide(a.getApplicationId(), Status.REJECTED, user, reason);
        System.out.println("Status is now " + r.getStatus() + ". Reason: " + r.getDecisionReason());
    }

    private void form(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        Path file = apps.generateForm(a.getApplicationId(), user);
        System.out.println("Application Form created: " + file.toAbsolutePath());
    }

    private void disburse(String user) throws ValidationException, SQLException {
        LoanApplication a = load();
        if (a == null) return;
        System.out.print("Disbursement reference (press Enter for automatic): ");
        String ref = in.nextLine().trim();
        DisbursementService.Receipt r = disb.disburse(a.getApplicationId(), ref, user);
        System.out.println("----- DISBURSEMENT CONFIRMATION -----");
        System.out.println("Application : " + r.applicationNumber());
        System.out.println("Customer    : " + r.customerName());
        System.out.println("Amount      : INR " + AmountFormatter.format(r.amount()));
        System.out.println("Reference   : " + r.reference());
        System.out.println("Date        : " + r.disbursedAt());
        System.out.println("-------------------------------------");
    }

    private void details() throws SQLException {
        LoanApplication a = load();
        if (a == null) return;
        System.out.println("Application : " + a.getApplicationNumber());
        System.out.println("Customer id : " + a.getCustomerId());
        System.out.println("Product     : " + a.getProduct());
        System.out.println("Status      : " + a.getStatus());
        System.out.println("Amount      : INR " + AmountFormatter.format(a.getRequestedAmount()));
        System.out.println("Tenure      : " + a.getTenureMonths() + " months");
        System.out.println("EMI         : INR " + AmountFormatter.format(a.getProposedEmi()));
        System.out.println("FOIR        : " + a.getFoirPercentage() + "%");
        System.out.println("Eligibility : " + a.getEligibilityReasons());
        System.out.println("Reviewer    : " + a.getReviewerCode());
        System.out.println("Decision    : " + a.getDecisionReason());
        System.out.println("Credit by   : " + a.getCreditApproverCode());
        System.out.println("Credit note : " + a.getCreditRemarks());

        try (Connection conn = DbConnection.getConnection()) {
            DisbursementDao.Row d = new DisbursementDao().findByApplication(conn, a.getApplicationId());
            if (d != null) {
                System.out.println("Disbursement:");
                System.out.println("  Reference : " + d.reference());
                System.out.println("  Amount    : INR " + AmountFormatter.format(d.amount()));
                System.out.println("  Date      : " + d.disbursedAt());
            }
        }

        System.out.println("History:");
        for (var e : apps.history(a.getApplicationId())) {
            System.out.println("  " + e.performedAt() + "  " + e.action() + " : "
                    + e.oldStatus() + " -> " + e.newStatus() + " by " + e.performedBy()
                    + " (" + e.remarks() + ")");
        }
    }
}