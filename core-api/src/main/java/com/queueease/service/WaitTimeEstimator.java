package com.queueease.service;

import java.util.List;

/**
 * Wait = (people ahead × rolling average of the last 10–20 completed tokens) / active counters.
 * Fewer than 10 samples falls back to the configured service average.
 */
public final class WaitTimeEstimator {

    public static final int MIN_SAMPLES = 10;
    public static final int MAX_SAMPLES = 20;

    private WaitTimeEstimator() {
    }

    public static int averageSeconds(List<Integer> recentDurationsNewestFirst, int configuredAverage) {
        if (recentDurationsNewestFirst == null || recentDurationsNewestFirst.size() < MIN_SAMPLES) {
            return Math.max(1, configuredAverage);
        }
        int n = Math.min(MAX_SAMPLES, recentDurationsNewestFirst.size());
        int sum = 0;
        for (int i = 0; i < n; i++) {
            sum += Math.max(1, recentDurationsNewestFirst.get(i));
        }
        return Math.max(1, sum / n);
    }

    public static int estimateWaitSeconds(int peopleAhead, int averageServiceSeconds, int activeCounters) {
        int counters = Math.max(1, activeCounters);
        int average = Math.max(1, averageServiceSeconds);
        if (peopleAhead <= 0) {
            return 0;
        }
        return (int) Math.ceil(peopleAhead * (average / (double) counters));
    }
}
