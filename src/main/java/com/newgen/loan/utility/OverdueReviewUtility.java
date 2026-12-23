package com.newgen.loan.utility;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.config.ProductRules;
import com.newgen.loan.dao.AlertDao;
import com.newgen.loan.dao.ApplicationDao;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.UtilityRunDao;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Status;
import com.newgen.loan.util.AmountFormatter;

public class OverdueReviewUtility {

    public record Result(int pending, int overdue, int newAlerts, Path csvFile) {
    }

    private static final Path DIR = Paths.get("reports");

    private final ApplicationDao appDao = new ApplicationDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final AlertDao alertDao = new AlertDao();
    private final UtilityRunDao runDao = new UtilityRunDao();

    public Result runOnce() throws SQLException, IOException {
        synchronized (OverdueReviewUtility.class) {
            return doRun();
        }
    }

    private Result doRun() throws SQLException, IOException {
        int runId;
        try (Connection conn = DbConnection.getConnection()) {
            runId = runDao.start(conn, BusinessClock.now());
        }

        try (Connection conn = DbConnection.getConnection()) {
            LocalDate today = BusinessClock.today();
            List<LoanApplication> pending = appDao.findByStatus(conn, Status.UNDER_REVIEW);

            StringBuilder csv = new StringBuilder(
                    "ApplicationNumber,Customer,Product,Amount,SubmittedDate,DaysWaiting,OverdueFlag\n");
            int overdue = 0;
            int newAlerts = 0;

            for (LoanApplication a : pending) {
                long days = ChronoUnit.DAYS.between(a.getSubmittedAt().toLocalDate(), today);
                boolean isOverdue = days > ProductRules.overdueDays();
                if (isOverdue) {
                    overdue++;
                    if (alertDao.insertIfAbsent(conn, a.getApplicationId(),
                            AlertDao.REVIEW_OVERDUE, BusinessClock.now())) {
                        newAlerts++;
                    }
                }
                Customer c = customerDao.findById(a.getCustomerId());
                csv.append(csvField(a.getApplicationNumber())).append(',')
                        .append(csvField(c == null ? "" : c.getName())).append(',')
                        .append(a.getProduct()).append(',')
                        .append(csvField(AmountFormatter.format(a.getRequestedAmount()))).append(',')
                        .append(a.getSubmittedAt().toLocalDate()).append(',')
                        .append(days).append(',')
                        .append(isOverdue ? "Yes" : "No").append('\n');
            }

            Files.createDirectories(DIR);
            Path file = DIR.resolve("pending_reviews_"
                    + today.format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv");
            Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);

            runDao.finish(conn, runId, BusinessClock.now(), "SUCCESS",
                    pending.size(), newAlerts, null);
            return new Result(pending.size(), overdue, newAlerts, file);
        } catch (SQLException | IOException | RuntimeException e) {
            markFailed(runId, e);
            throw e;
        }
    }

    private void markFailed(int runId, Exception cause) {
        try (Connection conn = DbConnection.getConnection()) {
            runDao.finish(conn, runId, BusinessClock.now(), "FAILED", 0, 0, cause.getMessage());
        } catch (SQLException ignored) {
            System.out.println("Could not record the failed run: " + ignored.getMessage());
        }
    }

    private static String csvField(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}