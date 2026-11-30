package com.queueease.service;

import com.queueease.domain.PriorityLevel;
import com.queueease.domain.TokenType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Call order: EMERGENCY, then due APPOINTMENT, then SENIOR/PRIORITY at
 * 1 priority token per {@code priorityRatio} normal tokens, then NORMAL by creation time.
 */
public final class QueueSimulator {

    public enum Band {
        EMERGENCY,
        APPOINTMENT,
        PRIORITY,
        NORMAL
    }

    public record Candidate(long id, long serviceId, Band band, Instant createdAt, Instant slotStart) {}

    public record Planned(long id, Instant expectedStart) {}

    public record ServicePool(long serviceId, int normalsSincePriority, List<Candidate> candidates) {}

    private QueueSimulator() {
    }

    public static Band bandOf(TokenType type, PriorityLevel level) {
        if (level == PriorityLevel.EMERGENCY) {
            return Band.EMERGENCY;
        }
        if (type == TokenType.APPOINTMENT) {
            return Band.APPOINTMENT;
        }
        if (type == TokenType.PRIORITY || level == PriorityLevel.SENIOR) {
            return Band.PRIORITY;
        }
        return Band.NORMAL;
    }

    public static List<Planned> plan(
            List<Candidate> waiting,
            int activeCounters,
            int avgServiceSeconds,
            int priorityRatio,
            int normalsSincePriority,
            Instant now
    ) {
        int counters = Math.max(1, activeCounters);
        int average = Math.max(1, avgServiceSeconds);
        List<Candidate> pool = new ArrayList<>(waiting);
        long[] freeAt = new long[counters];
        long nowSec = now.getEpochSecond();
        for (int i = 0; i < counters; i++) {
            freeAt[i] = nowSec;
        }
        int ratio = normalsSincePriority;
        List<Planned> planned = new ArrayList<>();
        int guard = pool.size() * 4 + 8;
        while (!pool.isEmpty() && guard-- > 0) {
            int counter = earliest(freeAt);
            Instant clock = Instant.ofEpochSecond(freeAt[counter]);
            Candidate next = pick(pool, ratio, priorityRatio, clock);
            if (next == null) {
                Instant soonest = pool.stream()
                        .map(Candidate::slotStart)
                        .filter(Objects::nonNull)
                        .min(Comparator.naturalOrder())
                        .orElse(null);
                if (soonest == null) {
                    break;
                }
                long jump = soonest.getEpochSecond();
                for (int i = 0; i < counters; i++) {
                    if (freeAt[i] < jump) {
                        freeAt[i] = jump;
                    }
                }
                continue;
            }
            planned.add(new Planned(next.id(), clock));
            pool.remove(next);
            if (next.band() == Band.NORMAL) {
                ratio++;
            } else if (next.band() == Band.PRIORITY) {
                ratio = 0;
            }
            freeAt[counter] = clock.getEpochSecond() + average;
        }
        return planned;
    }

    /**
     * Immediate next token across the services a counter can handle.
     * Ratio state stays per service so a busy normal queue cannot starve seniors on that service.
     */
    public static Candidate pickNext(List<ServicePool> pools, int priorityRatio, Instant now) {
        List<Candidate> all = pools.stream().flatMap(pool -> pool.candidates().stream()).toList();
        Candidate emergency = oldest(all, Band.EMERGENCY);
        if (emergency != null) {
            return emergency;
        }
        Candidate appointment = dueAppointment(all, now);
        if (appointment != null) {
            return appointment;
        }
        Candidate priorityDue = null;
        Candidate anyNormal = null;
        Candidate anyPriority = null;
        for (ServicePool pool : pools) {
            Candidate priority = oldest(pool.candidates(), Band.PRIORITY);
            Candidate normal = oldest(pool.candidates(), Band.NORMAL);
            if (priority != null && (normal == null || pool.normalsSincePriority() >= priorityRatio)) {
                priorityDue = older(priorityDue, priority);
            }
            anyNormal = older(anyNormal, normal);
            anyPriority = older(anyPriority, priority);
        }
        if (priorityDue != null) {
            return priorityDue;
        }
        if (anyNormal != null) {
            return anyNormal;
        }
        return anyPriority;
    }

    public static Candidate pick(List<Candidate> pool, int normalsSincePriority, int priorityRatio, Instant clock) {
        Candidate emergency = oldest(pool, Band.EMERGENCY);
        if (emergency != null) {
            return emergency;
        }
        Candidate appointment = dueAppointment(pool, clock);
        if (appointment != null) {
            return appointment;
        }
        Candidate priority = oldest(pool, Band.PRIORITY);
        Candidate normal = oldest(pool, Band.NORMAL);
        if (priority != null && (normal == null || normalsSincePriority >= priorityRatio)) {
            return priority;
        }
        if (normal != null) {
            return normal;
        }
        return priority;
    }

    private static Candidate dueAppointment(List<Candidate> pool, Instant clock) {
        return pool.stream()
                .filter(candidate -> candidate.band() == Band.APPOINTMENT)
                .filter(candidate -> candidate.slotStart() == null || !candidate.slotStart().isAfter(clock))
                .min(Comparator.comparing((Candidate candidate) ->
                                candidate.slotStart() == null ? Instant.EPOCH : candidate.slotStart())
                        .thenComparing(Candidate::createdAt)
                        .thenComparingLong(Candidate::id))
                .orElse(null);
    }

    private static Candidate oldest(List<Candidate> pool, Band band) {
        return pool.stream()
                .filter(candidate -> candidate.band() == band)
                .min(Comparator.comparing(Candidate::createdAt).thenComparingLong(Candidate::id))
                .orElse(null);
    }

    private static Candidate older(Candidate left, Candidate right) {
        if (left == null) {
            return right;
        }
        if (right == null) {
            return left;
        }
        int byTime = left.createdAt().compareTo(right.createdAt());
        if (byTime != 0) {
            return byTime < 0 ? left : right;
        }
        return left.id() <= right.id() ? left : right;
    }

    private static int earliest(long[] freeAt) {
        int index = 0;
        for (int i = 1; i < freeAt.length; i++) {
            if (freeAt[i] < freeAt[index]) {
                index = i;
            }
        }
        return index;
    }
}
