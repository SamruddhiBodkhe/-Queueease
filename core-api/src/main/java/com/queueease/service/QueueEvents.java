package com.queueease.service;

public final class QueueEvents {

    public static final String TOKEN_CREATED = "TOKEN_CREATED";
    public static final String TOKEN_CALLED = "TOKEN_CALLED";
    public static final String TOKEN_SERVING = "TOKEN_SERVING";
    public static final String TOKEN_COMPLETED = "TOKEN_COMPLETED";
    public static final String TOKEN_NO_SHOW = "TOKEN_NO_SHOW";
    public static final String TOKEN_CANCELLED = "TOKEN_CANCELLED";
    public static final String TOKEN_SKIPPED = "TOKEN_SKIPPED";
    public static final String TOKEN_TRANSFERRED = "TOKEN_TRANSFERRED";
    public static final String QUEUE_UPDATED = "QUEUE_UPDATED";
    public static final String COUNTER_STATUS_CHANGED = "COUNTER_STATUS_CHANGED";
    public static final String IN_APP_ALERT = "IN_APP_ALERT";

    private QueueEvents() {
    }

    public static String notificationType(String event) {
        return switch (event) {
            case TOKEN_CALLED -> "TOKEN_CALLED";
            case TOKEN_CANCELLED -> "CANCELLED";
            case TOKEN_NO_SHOW -> "NO_SHOW";
            default -> null;
        };
    }
}
