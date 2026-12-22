package com.newgen.loan.service;

import com.newgen.loan.config.BusinessClock;
import com.newgen.loan.config.DbConnection;
import com.newgen.loan.config.ProductRules;
import com.newgen.loan.dao.ApplicationDao;
import com.newgen.loan.dao.CustomerDao;
import com.newgen.loan.dao.HistoryDao;
import com.newgen.loan.exception.ValidationException;
import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.model.Status;
import com.newgen.loan.util.AmountFormatter;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

public class ApplicationService {

    private final ApplicationDao appDao = new ApplicationDao();
    private final HistoryDao historyDao = new HistoryDao();
    private final CustomerDao customerDao = new CustomerDao();

    // Test switch: when true, submit() fails after the update to prove rollback.
    private boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    // ------------------------------------------------------------ validation

    private List<String> validateInputs(BigDecimal amount, int tenure,
                                        BigDecimal income, BigDecimal obligations) {
        List<String> errors = new ArrayList<>();
        if (amount == null || amount.signum() <= 0) {
            errors.add("Requested amount must be positive");
        }
        if (tenure <= 0) {
            errors.add("Tenure must be a whole number of months, greater than 0");
        }
        if (income == null || income.signum() <= 0) {
            errors.add("Monthly income must be positive");
        }
        if (obligations == null || obligations.signum() < 0) {
            errors.add("Existing obligations cannot be negative");
        }
        return errors;
    }

    // ------------------------------------------------------------ draft

    public LoanApplication createDraft(LoanApplication a, String userCode)
            throws ValidationException, SQLException {
        List<String> errors = validateInputs(a.getRequestedAmount(), a.getTenureMonths(),
                a.getMonthlyIncome(), a.getExistingMonthlyObligations());
        if (a.getProduct() == null) {
            errors.add("Product is required");
        }
        if (customerDao.findById(a.getCustomerId()) == null) {
            errors.add("Customer not found: id " + a.getCustomerId());
        }
        if (a.getBranchCode() == null || a.getBranchCode().isBlank()) {
            errors.add("Branch code is required");
        } else if (a.getBranchCode().trim().length() > 10) {
            errors.add("Branch code must be 10 characters or less");
        }
        if (a.getBranchName() == null || a.getBranchName().isBlank()) {
            errors.add("Branch name is required");
        } else if (a.getBranchName().trim().length() > 100) {
            errors.add("Branch name must be 100 characters or less");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        a.setBranchCode(a.getBranchCode().trim().toUpperCase());
        a.setBranchName(a.getBranchName().trim());

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (appDao.existsActive(conn, a.getCustomerId(), a.getProduct())) {
                    throw new ValidationException(List.of(
                            "Customer already has an active " + a.getProduct()
                                    + " application (DRAFT, UNDER_REVIEW or APPROVED)"));
                }
                a.setStatus(Status.DRAFT);
                a.setCreatedAt(BusinessClock.now());
                appDao.insert(conn, a);
                historyDao.insert(conn, a.getApplicationId(), "CREATE", null,
                        Status.DRAFT, userCode, BusinessClock.now(), "Draft created");
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
        return a;
    }

    public LoanApplication editDraft(int applicationId, BigDecimal amount, int tenure,
                                     BigDecimal income, BigDecimal obligations,
                                     String userCode)
            throws ValidationException, SQLException {
        List<String> errors = validateInputs(amount, tenure, income, obligations);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.DRAFT) {
                    throw new ValidationException(List.of(
                            "Only DRAFT applications can be edited (this one is "
                                    + a.getStatus() + ")"));
                }
                a.setRequestedAmount(amount);
                a.setTenureMonths(tenure);
                a.setMonthlyIncome(income);
                a.setExistingMonthlyObligations(obligations);

                if (appDao.updateDraft(conn, a) != 1) {
                    throw new ValidationException(List.of("Draft could not be updated"));
                }
                historyDao.insert(conn, applicationId, "EDIT", Status.DRAFT,
                        Status.DRAFT, userCode, BusinessClock.now(), "Draft edited");
                conn.commit();
                return a;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    // ------------------------------------------------------------ lookups

    public LoanApplication findById(int id) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return appDao.findById(conn, id);
        }
    }

    public LoanApplication findByNumber(String number) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return appDao.findByNumber(conn, number);
        }
    }

    public List<LoanApplication> findByCustomer(int customerId) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return appDao.findByCustomer(conn, customerId);
        }
    }

    public List<HistoryDao.HistoryEntry> history(int applicationId) throws SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            return historyDao.findByApplication(conn, applicationId);
        }
    }

    // ------------------------------------------------------------ submit

    public LoanApplication submit(int applicationId, String userCode)
            throws ValidationException, SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.DRAFT) {
                    throw new ValidationException(List.of(
                            "Invalid transition: only DRAFT can be submitted (this one is "
                                    + a.getStatus() + ")"));
                }

                Customer customer = customerDao.findById(a.getCustomerId());
                if (customer == null) {
                    throw new ValidationException(
                            List.of("Customer not found for this application"));
                }
                ProductRules.Rule rule = ProductRules.forProduct(a.getProduct());
                List<String> reasons = new ArrayList<>();

                LocalDate today = BusinessClock.today();
                LocalDate dob = customer.getDateOfBirth();
                if (dob.isAfter(today)) {
                    reasons.add("Date of birth is in the future");
                } else {
                    int age = Period.between(dob, today).getYears();
                    if (age < ProductRules.minAge() || age > ProductRules.maxAge()) {
                        reasons.add("Age must be between " + ProductRules.minAge() + " and "
                                + ProductRules.maxAge() + " (applicant is " + age + ")");
                    }
                }

                if (a.getRequestedAmount().compareTo(rule.minAmount()) < 0
                        || a.getRequestedAmount().compareTo(rule.maxAmount()) > 0) {
                    reasons.add("Amount must be between "
                            + AmountFormatter.format(rule.minAmount())
                            + " and " + AmountFormatter.format(rule.maxAmount()));
                }
                if (a.getTenureMonths() < rule.minTenure()
                        || a.getTenureMonths() > rule.maxTenure()) {
                    reasons.add("Tenure must be between " + rule.minTenure() + " and "
                            + rule.maxTenure() + " months");
                }
                if (a.getMonthlyIncome().compareTo(rule.minIncome()) < 0) {
                    reasons.add("Monthly income must be at least "
                            + AmountFormatter.format(rule.minIncome()));
                }

                BigDecimal emi = EmiCalculator.calculateEmi(
                        a.getRequestedAmount(), rule.interestRate(), a.getTenureMonths());
                // Rounded FOIR is stored and displayed; the pass/fail test below is exact.
                BigDecimal foir = EmiCalculator.calculateFoir(
                        a.getExistingMonthlyObligations(), emi, a.getMonthlyIncome());

                BigDecimal paymentsX100 = a.getExistingMonthlyObligations().add(emi)
                        .multiply(BigDecimal.valueOf(100));
                BigDecimal limitX100 = ProductRules.maxFoir().multiply(a.getMonthlyIncome());
                if (paymentsX100.compareTo(limitX100) > 0) {
                    BigDecimal exactFoir = paymentsX100.divide(
                            a.getMonthlyIncome(), 4, RoundingMode.HALF_UP);
                    reasons.add("FOIR " + exactFoir + "% is above the maximum "
                            + ProductRules.maxFoir() + "%");
                }

                boolean eligible = reasons.isEmpty();
                Status target = eligible ? Status.UNDER_REVIEW : Status.REJECTED;
                if (!a.getStatus().canMoveTo(target)) {
                    throw new ValidationException(List.of(
                            "Invalid transition: " + a.getStatus() + " to " + target));
                }

                LocalDateTime now = BusinessClock.now();
                a.setAnnualInterestRate(rule.interestRate());
                a.setProposedEmi(emi);
                a.setFoirPercentage(foir);
                a.setEligible(eligible);
                a.setEligibilityReasons(eligible
                        ? "All eligibility rules passed" : String.join("; ", reasons));
                a.setStatus(target);
                a.setSubmittedAt(now);
                if (!eligible) {
                    a.setDecidedAt(now);
                    a.setReviewerCode("SYSTEM");
                    a.setDecisionReason(a.getEligibilityReasons());
                }

                if (appDao.updateSubmission(conn, a) != 1) {
                    throw new ValidationException(List.of("Application could not be submitted"));
                }
                if (simulateFailure) {
                    throw new SQLException("Simulated failure after update (rollback test)");
                }
                historyDao.insert(conn, applicationId, "SUBMIT", Status.DRAFT, target,
                        userCode, now, eligible
                                ? "Passed eligibility, sent for review"
                                : "Rejected: " + a.getEligibilityReasons());
                conn.commit();
                return a;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    // ------------------------------------------------------------ reviewer decision

    public LoanApplication decide(int applicationId, Status target,
                                  String reviewerCode, String reason)
            throws ValidationException, SQLException {
        List<String> errors = new ArrayList<>();
        if (target != Status.CREDIT_APPROVAL && target != Status.REJECTED) {
            errors.add("A reviewer can only approve (send to credit approval) or reject");
        }
        if (reviewerCode == null || reviewerCode.isBlank()) {
            errors.add("Reviewer code is required");
        } else if (reviewerCode.trim().length() > 20) {
            errors.add("Reviewer code must be 20 characters or less");
        }
        if (target == Status.REJECTED && (reason == null || reason.isBlank())) {
            errors.add("Rejection reason is required");
        }
        if (reason != null && reason.trim().length() > 500) {
            errors.add("Reason must be 500 characters or less");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.UNDER_REVIEW
                        || !a.getStatus().canMoveTo(target)) {
                    throw new ValidationException(List.of(
                            "Invalid transition: only UNDER_REVIEW can be decided (this one is "
                                    + a.getStatus() + ")"));
                }

                LocalDateTime now = BusinessClock.now();
                Status old = a.getStatus();
                String reviewer = reviewerCode.trim();
                a.setStatus(target);
                a.setDecidedAt(now);
                a.setReviewerCode(reviewer);
                a.setDecisionReason((reason == null || reason.isBlank())
                        ? "Approved by reviewer" : reason.trim());

                if (appDao.updateDecision(conn, a) != 1) {
                    throw new ValidationException(List.of("Decision could not be saved"));
                }
                    historyDao.insert(conn, applicationId,
                        target == Status.CREDIT_APPROVAL ? "REVIEW_APPROVE" : "REJECT",
                        old, target, reviewer, now, a.getDecisionReason());
                conn.commit();
                return a;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
    public LoanApplication creditDecide(int applicationId, Status target,
                                        String userCode, String reason)
            throws ValidationException, SQLException {
        List<String> errors = new ArrayList<>();
        if (target != Status.APPROVED && target != Status.REJECTED) {
            errors.add("Credit approval can only approve or reject");
        }
        if (userCode == null || userCode.isBlank()) {
            errors.add("User code is required");
        } else if (userCode.trim().length() > 20) {
            errors.add("User code must be 20 characters or less");
        }
        if (target == Status.REJECTED && (reason == null || reason.isBlank())) {
            errors.add("Rejection reason is required");
        }
        if (reason != null && reason.trim().length() > 500) {
            errors.add("Reason must be 500 characters or less");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.CREDIT_APPROVAL
                        || !a.getStatus().canMoveTo(target)) {
                    throw new ValidationException(List.of(
                            "Invalid transition: only CREDIT_APPROVAL can be decided here "
                                    + "(this one is " + a.getStatus() + ")"));
                }
                LocalDateTime now = BusinessClock.now();
                Status old = a.getStatus();
                String user = userCode.trim();
                String remarks = (reason == null || reason.isBlank())
                        ? "Credit approved" : reason.trim();
                a.setStatus(target);
                a.setDecidedAt(now);
                a.setDecisionReason(remarks);
                a.setCreditApproverCode(user);
                a.setCreditDecidedAt(now);
                a.setCreditRemarks(remarks);

                if (appDao.updateCreditDecision(conn, a) != 1) {
                    throw new ValidationException(List.of("Credit decision could not be saved"));
                }
                historyDao.insert(conn, applicationId,
                        target == Status.APPROVED ? "CREDIT_APPROVE" : "CREDIT_REJECT",
                        old, target, user, now, remarks);
                conn.commit();
                return a;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    // ------------------------------------------------------------ application form

    public Path generateForm(int applicationId, String userCode)
            throws ValidationException, SQLException {
        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                LoanApplication a = appDao.findById(conn, applicationId);
                if (a == null) {
                    throw new ValidationException(List.of("Application not found"));
                }
                if (a.getStatus() != Status.APPROVED) {
                    throw new ValidationException(List.of(
                            "Application Form can be generated only for APPROVED applications"
                                    + " (this one is " + a.getStatus() + ")"));
                }
                Customer c = customerDao.findById(a.getCustomerId());
                if (c == null) {
                    throw new ValidationException(
                            List.of("Customer not found for this application"));
                }

                Path file;
                try {
                    file = ApplicationFormGenerator.generate(a, c);
                } catch (IOException e) {
                    throw new ValidationException(List.of(
                            "Could not write the form file: " + e.getMessage()));
                }

                historyDao.insert(conn, applicationId, "FORM_GENERATED",
                        Status.APPROVED, Status.APPROVED, userCode, BusinessClock.now(),
                        "Application Form: " + file);
                conn.commit();
                return file;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
}