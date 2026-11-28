package com.newgen.loan.service;

import com.newgen.loan.model.Customer;
import com.newgen.loan.model.LoanApplication;
import com.newgen.loan.util.AmountFormatter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;

public class ApplicationFormGenerator {

    private static final Path DIR = Paths.get("forms");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm:ss");

    public static Path generate(LoanApplication a, Customer c) throws IOException {
        Files.createDirectories(DIR);
        Path file = DIR.resolve("ApplicationForm_" + a.getApplicationNumber() + ".txt");

        StringBuilder sb = new StringBuilder();
        sb.append("==============================================\n");
        sb.append("           LOAN APPLICATION FORM\n");
        sb.append("==============================================\n");
        sb.append("Application No   : ").append(a.getApplicationNumber()).append('\n');
        sb.append("Branch           : ").append(a.getBranchName())
                .append(" (").append(a.getBranchCode()).append(")\n\n");

        sb.append("APPLICANT\n");
        sb.append("Customer ID      : ").append(c.getCustomerId()).append('\n');
        sb.append("Name             : ").append(c.getName()).append('\n');
        sb.append("Date of birth    : ").append(c.getDateOfBirth()).append('\n');
        sb.append("Mobile           : ").append(c.getMobile()).append('\n');
        sb.append("Address          : ").append(c.getAddress()).append('\n');
        sb.append("KYC              : ").append(c.getKycDetails()).append("\n\n");

        sb.append("LOAN\n");
        sb.append("Product          : ").append(a.getProduct()).append('\n');
        sb.append("Amount (INR)     : ").append(AmountFormatter.format(a.getRequestedAmount())).append('\n');
        sb.append("Tenure (months)  : ").append(a.getTenureMonths()).append('\n');
        sb.append("Interest rate    : ").append(a.getAnnualInterestRate()).append("% per year\n");
        sb.append("Monthly EMI (INR): ").append(AmountFormatter.format(a.getProposedEmi())).append('\n');
        sb.append("Monthly income   : ").append(AmountFormatter.format(a.getMonthlyIncome())).append('\n');
        sb.append("Obligations      : ").append(AmountFormatter.format(a.getExistingMonthlyObligations())).append('\n');
        sb.append("FOIR             : ").append(a.getFoirPercentage()).append("%\n\n");

        sb.append("APPROVAL\n");
        sb.append("Status           : ").append(a.getStatus()).append('\n');
        sb.append("Submitted at     : ").append(a.getSubmittedAt().format(STAMP)).append('\n');
        sb.append("Approved at      : ").append(a.getDecidedAt().format(STAMP)).append('\n');
        sb.append("Reviewer         : ").append(a.getReviewerCode()).append('\n');
        sb.append("Remarks          : ").append(a.getDecisionReason()).append('\n');
        sb.append("==============================================\n");

        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        return file;
    }
}