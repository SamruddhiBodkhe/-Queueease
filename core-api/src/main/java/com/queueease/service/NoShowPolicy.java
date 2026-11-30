package com.queueease.service;

import java.time.Instant;

/**
 * A called token is recalled every {@code recallIntervalSeconds}.
 * The desk may recall it {@code maxMissedCalls} times. The next unanswered
 * interval after that marks the token as a no-show.
 */
public final class NoShowPolicy {

    public enum Decision {
        WAIT,
        RECALL,
        NO_SHOW
    }

    private NoShowPolicy() {
    }

    public static Decision decide(
            int missedCalls,
            int maxMissedCalls,
            Instant calledAt,
            Instant now,
            int recallIntervalSeconds
    ) {
        if (calledAt == null || now.isBefore(calledAt.plusSeconds(recallIntervalSeconds))) {
            return Decision.WAIT;
        }
        if (missedCalls >= maxMissedCalls) {
            return Decision.NO_SHOW;
        }
        return Decision.RECALL;
    }

    public static Decision manualRecall(int missedCalls, int maxMissedCalls) {
        if (missedCalls >= maxMissedCalls) {
            return Decision.NO_SHOW;
        }
        return Decision.RECALL;
    }
}
