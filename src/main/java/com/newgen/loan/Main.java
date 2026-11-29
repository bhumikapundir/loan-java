package com.newgen.loan;

import com.newgen.loan.config.ProductRules;
import com.newgen.loan.console.MainMenu;
import com.newgen.loan.utility.OverdueScheduler;

public class Main {
    public static void main(String[] args) {
        OverdueScheduler scheduler = new OverdueScheduler();
        scheduler.start(ProductRules.runTime());
        new MainMenu().run();
        scheduler.stop();
    }
}