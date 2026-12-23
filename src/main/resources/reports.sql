-- name: R1_APPLICATION_REGISTER
-- params: product ('' for all), product, status ('' for all), status
SELECT a.application_number,
       c.name AS customer,
       a.product,
       a.requested_amount,
       a.proposed_emi,
       a.status,
       DATE(a.submitted_at) AS submitted_on
FROM loan_application a
JOIN customer c ON c.customer_id = a.customer_id
WHERE (? = '' OR a.product = ?)
  AND (? = '' OR a.status = ?)
ORDER BY a.application_id

-- name: R2A_PIPELINE_BY_PRODUCT_STATUS
-- params: none
SELECT a.product,
       a.status,
       COUNT(*) AS applications,
       SUM(a.requested_amount) AS total_requested
FROM loan_application a
GROUP BY a.product, a.status
ORDER BY a.product, a.status

-- name: R2B_PIPELINE_BY_BRANCH_PRODUCT
-- params: none
SELECT a.branch_code,
       a.branch_name,
       a.product,
       COUNT(*) AS applications,
       SUM(a.requested_amount) AS total_requested
FROM loan_application a
GROUP BY a.branch_code, a.branch_name, a.product
ORDER BY a.branch_code, a.product

-- name: R3A_DISBURSEMENT_DAILY
-- params: from date, to date
SELECT DATE(d.disbursed_at) AS period,
       COUNT(*) AS disbursements,
       SUM(d.amount) AS total_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY DATE(d.disbursed_at)
ORDER BY period

-- name: R3B_DISBURSEMENT_MONTHLY
-- params: from date, to date
SELECT DATE_FORMAT(d.disbursed_at, '%Y-%m') AS period,
       COUNT(*) AS disbursements,
       SUM(d.amount) AS total_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY DATE_FORMAT(d.disbursed_at, '%Y-%m')
ORDER BY period

-- name: R3C_DISBURSEMENT_QUARTERLY
-- params: from date, to date
SELECT CONCAT(YEAR(d.disbursed_at), '-Q', QUARTER(d.disbursed_at)) AS period,
       COUNT(*) AS disbursements,
       SUM(d.amount) AS total_amount
FROM disbursement d
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY period
ORDER BY period

-- name: R3D_DISBURSEMENT_BY_BRANCH
-- params: from date, to date
SELECT DATE(d.disbursed_at) AS period,
       a.branch_code,
       a.branch_name,
       COUNT(*) AS disbursements,
       SUM(d.amount) AS total_amount
FROM disbursement d
JOIN loan_application a ON a.application_id = d.application_id
WHERE DATE(d.disbursed_at) BETWEEN ? AND ?
GROUP BY DATE(d.disbursed_at), a.branch_code, a.branch_name
ORDER BY period, a.branch_code

-- name: R4_OVERDUE_REVIEWS
-- params: business date, business date, overdue days
SELECT a.application_number,
       c.name AS customer,
       a.requested_amount,
       DATE(a.submitted_at) AS submitted_on,
       DATEDIFF(?, DATE(a.submitted_at)) AS days_waiting
FROM loan_application a
JOIN customer c ON c.customer_id = a.customer_id
WHERE a.status = 'UNDER_REVIEW'
  AND DATEDIFF(?, DATE(a.submitted_at)) > ?
ORDER BY days_waiting DESC, a.application_id

-- name: R5_CUSTOMERS_WITHOUT_DISBURSEMENT
-- params: none
SELECT c.customer_id,
       c.name,
       c.mobile,
       COUNT(a.application_id) AS applications
FROM customer c
JOIN loan_application a ON a.customer_id = c.customer_id
WHERE NOT EXISTS (
    SELECT 1
    FROM loan_application a2
    JOIN disbursement d ON d.application_id = a2.application_id
    WHERE a2.customer_id = c.customer_id
)
GROUP BY c.customer_id, c.name, c.mobile
ORDER BY c.customer_id

-- name: R6_REPEAT_APPLICANTS
-- params: none
SELECT c.customer_id,
       c.name,
       COUNT(a.application_id) AS applications,
       SUM(a.requested_amount) AS total_requested
FROM customer c
JOIN loan_application a ON a.customer_id = c.customer_id
GROUP BY c.customer_id, c.name
HAVING COUNT(a.application_id) > 1
ORDER BY applications DESC, c.customer_id