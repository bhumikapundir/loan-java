package com.newgen.loan.console;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.ProductRules;
import com.newgen.loan.dao.ReportDao;
import com.newgen.loan.model.Product;
import com.newgen.loan.model.Status;
import com.newgen.loan.util.TablePrinter;

public class ReportMenu {

    private final Scanner in;
    private final ReportDao reports = new ReportDao();

    public ReportMenu(Scanner in) {
        this.in = in;
    }

    public void run() {
        while (true) {
            System.out.println();
            System.out.println("===== REPORTS =====");
            System.out.println("1. Application register");
            System.out.println("2. Product pipeline");
            System.out.println("3. Disbursement report (date range)");
            System.out.println("4. Overdue reviews");
            System.out.println("5. Customers without disbursement");
            System.out.println("6. Repeat applicants");
            System.out.println("0. Back");
            System.out.print("Choose: ");
            String choice = in.nextLine().trim();

            try {
                switch (choice) {
                    case "1":
                        register();
                        break;
                    case "2":
                        pipeline();
                        break;
                    case "3":
                        disbursement();
                        break;
                    case "4":
                        overdue();
                        break;
                    case "5":
                        show("Customers without disbursement",
                                reports.run("R5_CUSTOMERS_WITHOUT_DISBURSEMENT"));
                        break;
                    case "6":
                        show("Repeat applicants",
                                reports.run("R6_REPEAT_APPLICANTS"));
                        break;
                    case "0":
                        return;
                    default:
                        System.out.println("Invalid choice, please try again.");
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }

    private void show(String title, ReportDao.Table table) {
        System.out.println();
        System.out.println("--- " + title + " ---");
        TablePrinter.print(table);
    }

    private void register() throws SQLException {
        System.out.print("Product (PERSONAL / EDUCATION, Enter for all): ");
        String product = in.nextLine().trim().toUpperCase();
       System.out.print("Status (DRAFT / UNDER_REVIEW / CREDIT_APPROVAL / APPROVED / REJECTED / "
        + "DISBURSED / EXIT, Enter for all): ");
        String status = in.nextLine().trim().toUpperCase();
        try {
            if (!product.isEmpty()) {
                Product.valueOf(product);
            }
            if (!status.isEmpty()) {
                Status.valueOf(status);
            }
        } catch (IllegalArgumentException e) {
            System.out.println("Unknown product or status. Please use the names shown.");
            return;
        }
        show("Application register",
                reports.run("R1_APPLICATION_REGISTER", product, product, status, status));
    }

    private void pipeline() throws SQLException {
        show("Pipeline by product and status", reports.run("R2A_PIPELINE_BY_PRODUCT_STATUS"));
        show("Pipeline by branch and product", reports.run("R2B_PIPELINE_BY_BRANCH_PRODUCT"));
    }

    private void disbursement() throws SQLException {
        LocalDate from;
        LocalDate to;
        try {
            System.out.print("From date (yyyy-mm-dd): ");
            from = LocalDate.parse(in.nextLine().trim());
            System.out.print("To date   (yyyy-mm-dd): ");
            to = LocalDate.parse(in.nextLine().trim());
        } catch (DateTimeParseException e) {
            System.out.println("Invalid date. Use the format yyyy-mm-dd.");
            return;
        }
        if (to.isBefore(from)) {
            System.out.println("The end date cannot be before the start date.");
            return;
        }
        System.out.println("1. Daily   2. Monthly   3. Quarterly   4. Branch-wise");
        System.out.print("Choose: ");
        String name;
        switch (in.nextLine().trim()) {
            case "1":
                name = "R3A_DISBURSEMENT_DAILY";
                break;
            case "2":
                name = "R3B_DISBURSEMENT_MONTHLY";
                break;
            case "3":
                name = "R3C_DISBURSEMENT_QUARTERLY";
                break;
            case "4":
                name = "R3D_DISBURSEMENT_BY_BRANCH";
                break;
            default:
                System.out.println("Invalid choice.");
                return;
        }
        show("Disbursements " + from + " to " + to, reports.run(name, from, to));
    }

    private void overdue() throws SQLException {
        LocalDate today = BusinessClock.today();
        show("Overdue reviews as of " + today + " (more than " + ProductRules.overdueDays()
                + " days)",
                reports.run("R4_OVERDUE_REVIEWS", today, today,
                        ProductRules.overdueDays()));
    }
}
