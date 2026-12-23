package com.newgen.loan;

import com.newgen.loan.service.DisbursementService;

public class RollbackDemo {
    public static void main(String[] args) {
        int id = 6;   // change to D's id
        DisbursementService service = new DisbursementService();
        service.setSimulateFailure(true);   // force a failure halfway
        try {
            service.disburse(id, null, "REV01");
            System.out.println("Unexpected: it was disbursed");
        } catch (Exception e) {
            System.out.println("Failed as expected: " + e.getMessage());
        }
    }
}