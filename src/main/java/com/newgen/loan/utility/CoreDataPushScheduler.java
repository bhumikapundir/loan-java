package com.newgen.loan.utility;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class CoreDataPushScheduler {

    private final CoreDataPush push = new CoreDataPush();
    private ScheduledExecutorService executor;

    public synchronized void start(int intervalSeconds) {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "core-data-push");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            try {
                CoreDataPush.Result r = push.pushPending();
                if (r.pushed() > 0 || r.failed() > 0) {
                    System.out.println("[CorePush] pushed=" + r.pushed() + ", failed=" + r.failed());
                }
            } catch (Exception e) {
                System.out.println("[CorePush] Run failed: " + e.getMessage());
            }
        }, 2, intervalSeconds, TimeUnit.SECONDS);
        System.out.println("[CorePush] Running every " + intervalSeconds + " seconds");
    }

    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}