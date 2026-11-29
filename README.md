# loan-java
# Mini Loan Origination Application

A menu-driven console application that takes a customer from loan application to
eligibility assessment, review, simulated disbursement and core-banking push.
Built with Java 17, JDBC and MySQL.

## Features

- Create and search customers (by id, mobile or name)
- PERSONAL and EDUCATION loan applications: create draft, edit draft, submit
- Eligibility on submission: age, product limits, minimum income, EMI and FOIR,
  with every failed rule shown
- Reviewer approve / reject (rejection reason is mandatory)
- Application Form generation for approved applications
- One-time disbursement with a unique reference, in a single transaction
- Application history (action, old/new status, user, time, remarks)
- Six SQL reports, available from the menu
- Overdue-review utility (daily scheduler, `REVIEW_OVERDUE` alerts, CSV export,
  "Run Utility Now")
- CoreDataPush utility (pushes disbursed cases to `ng_core_banking`, moves them to `EXIT`)

## Requirements

- JDK 17 or higher
- MySQL 8
- Maven 3.9 or higher

## Setup

1. Create the database and tables by running `sql/schema.sql` in MySQL Workbench
   (it can be re-run; it drops and recreates the tables).
2. Copy `src/main/resources/config.example.properties` to
   `src/main/resources/config.properties` and put your MySQL password in it.
3. Build:

   ```
   mvn clean compile
   ```

## Run

- From VS Code or an IDE: run `com.newgen.loan.Main`.
- Or from the terminal:

  ```
  mvn compile exec:java -Dexec.mainClass=com.newgen.loan.Main
  ```

The background utilities start with the application and stop when you exit.

## Configuration

| File | Purpose |
|---|---|
| `config.properties` | Database URL, user and password (not committed) |
| `rules.properties` | Product limits, age limits, FOIR limit, overdue days, utility run time, core-push interval |

All business limits are read from `rules.properties`, so they can be changed
without touching the code.

## Business date

`BusinessClock` supplies the business date (defaults to today). All business
timestamps use that date with the current time, so age boundaries and review
ageing can be tested without waiting.

## Project structure

```
sql/                     schema.sql, cleanup.sql
src/main/resources/      rules.properties, reports.sql, config.example.properties
src/main/java/com/newgen/loan/
    config/              DbConnection, BusinessClock, ProductRules
    model/               Customer, LoanApplication, Product, Status
    dao/                 JDBC access for each table, ReportDao
    service/             Customer, Application and Disbursement services, EMI calculator
    utility/             Overdue review utility, CoreDataPush and their schedulers
    console/             Menus
    util/                Amount formatter (Indian grouping), table printer
    exception/           ValidationException
```

## Output folders

- `forms/` holds generated Application Forms.
- `reports/` holds the pending-review CSV files.

Both are created at run time and are not committed.

## Cleaning test data

`sql/cleanup.sql` removes only the customers whose name starts with `Test Customer`,
together with their applications, history, alerts, disbursements and core-banking rows.