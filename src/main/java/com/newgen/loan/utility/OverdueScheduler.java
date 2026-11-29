package com.newgen.loan.utility;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class OverdueScheduler {

    private final OverdueReviewUtility utility = new OverdueReviewUtility();
    private ScheduledExecutorService executor;

    private Runnable task() {
        return () -> {
            try {
                OverdueReviewUtility.Result r = utility.runOnce();
                System.out.println("[Scheduler] Run done: pending=" + r.pending()
                        + ", overdue=" + r.overdue() + ", new alerts=" + r.newAlerts()
                        + ", file=" + r.csvFile());
            } catch (Exception e) {
                System.out.println("[Scheduler] Run failed: " + e.getMessage());
            }
        };
    }

    public synchronized void start(LocalTime runAt) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.with(runAt);
        if (!next.isAfter(now)) {
            next = next.plusDays(1);
        }
        long delaySeconds = Duration.between(now, next).getSeconds();
        startWithDelay(delaySeconds, TimeUnit.DAYS.toSeconds(1));
        System.out.println("[Scheduler] Overdue utility will run daily at " + runAt
                + " (next run: " + next + ")");
    }

    public synchronized void startWithDelay(long delaySeconds, long periodSeconds) {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "overdue-scheduler");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleAtFixedRate(task(), delaySeconds, periodSeconds, TimeUnit.SECONDS);
    }

    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}