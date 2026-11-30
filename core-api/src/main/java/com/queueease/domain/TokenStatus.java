package com.queueease.domain;

public enum TokenStatus {
    WAITING,
    CALLED,
    SERVING,
    COMPLETED,
    NO_SHOW,
    CANCELLED,
    SKIPPED,
    TRANSFERRED;

    public boolean isActive() {
        return this == WAITING || this == CALLED || this == SERVING;
    }

    public boolean isTerminal() {
        return !isActive();
    }
}
