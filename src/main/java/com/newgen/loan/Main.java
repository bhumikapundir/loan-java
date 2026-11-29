package com.newgen.loan;

import com.newgen.loan.config.ProductRules;
import com.newgen.loan.console.MainMenu;
import com.newgen.loan.utility.CoreDataPushScheduler;
import com.newgen.loan.utility.OverdueScheduler;

public class Main {
    public static void main(String[] args) {
        OverdueScheduler overdue = new OverdueScheduler();
        CoreDataPushScheduler corePush = new CoreDataPushScheduler();
        overdue.start(ProductRules.runTime());
        corePush.start(ProductRules.corePushSeconds());

        new MainMenu().run();

        overdue.stop();
        corePush.stop();
    }
}