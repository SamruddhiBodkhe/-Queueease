package com.queueease.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class Views {

    private Views() {
    }

    public record Auth(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInSeconds,
            Profile profile
    ) {}

    public record Profile(Long id, Long orgId, String name, String email, String phone, String role) {}

    public record Organization(
            long id,
            String name,
            String type,
            String address,
            String timezone,
            LocalTime openTime,
            LocalTime closeTime,
            String workingDays,
            boolean queueOpen
    ) {}

    public record Settings(
            long orgId,
            int alertBeforeN,
            int maxMissedCalls,
            int recallIntervalSeconds,
            int gracePeriodSeconds,
            int priorityRatio,
            LocalTime resetTime
    ) {}

    public record Service(
            long id,
            long orgId,
            String name,
            String codePrefix,
            int avgServiceSeconds,
            int maxQueueSize,
            boolean active,
            Integer estimatedWaitSeconds
    ) {}

    public record Staff(long id, long orgId, String name, String email, String phone) {}

    public record Counter(
            long id,
            long orgId,
            String name,
            String status,
            Long staffUserId,
            String staffName,
            List<Long> serviceIds,
            Token current,
            List<Token> upNext,
            int waiting,
            int avgServiceSeconds,
            int avgWaitSeconds
    ) {}

    public record Token(
            long id,
            long orgId,
            long serviceId,
            String serviceName,
            Long counterId,
            String counterName,
            String customerName,
            String customerPhone,
            String displayCode,
            int tokenNumber,
            String priorityLevel,
            String type,
            String status,
            int missedCalls,
            int peopleAhead,
            int estimatedWaitSeconds,
            List<String> nowServing,
            Instant createdAt,
            Instant calledAt,
            Instant startedAt,
            Instant completedAt,
            boolean steppedOut,
            Instant graceExpiresAt,
            String notifyChannel
    ) {}

    public record QueueEntry(
            long tokenId,
            String displayCode,
            String status,
            String type,
            String priorityLevel,
            int peopleAhead,
            int estimatedWaitSeconds,
            String customerName
    ) {}

    public record QueueSnapshot(
            long serviceId,
            String serviceName,
            String codePrefix,
            List<String> nowServing,
            int waitingCount,
            int activeCounters,
            int averageServiceSeconds,
            int estimatedWaitForNewSeconds,
            Instant asOf,
            List<QueueEntry> entries
    ) {}

    public record DisplayCounter(
            long id,
            String name,
            String status,
            String currentToken,
            String serviceName,
            String priorityLevel
    ) {}

    public record DisplayToken(
            String displayCode,
            String serviceName,
            String priorityLevel,
            String type
    ) {}

    public record Display(
            long orgId,
            String orgName,
            String timezone,
            boolean queueOpen,
            int averageWaitSeconds,
            Instant serverTime,
            List<DisplayCounter> counters,
            List<DisplayToken> nextUp
    ) {}

    public record Appointment(
            long id,
            long orgId,
            long serviceId,
            String serviceName,
            String customerName,
            String customerPhone,
            Instant slotStart,
            Long tokenId,
            String status
    ) {}

    public record Summary(
            LocalDate from,
            LocalDate to,
            long total,
            long completed,
            long noShow,
            long cancelled,
            long waiting,
            double noShowRate,
            double cancellationRate,
            Double avgWaitSeconds,
            Double avgServiceSeconds
    ) {}

    public record ServiceReport(
            long serviceId,
            String serviceName,
            long completed,
            long noShow,
            long cancelled,
            Double avgWaitSeconds,
            Double avgServiceSeconds,
            long total
    ) {}

    public record CounterReport(
            long counterId,
            String counterName,
            long completed,
            long noShow,
            Double avgWaitSeconds,
            Double avgServiceSeconds,
            long total
    ) {}

    public record PeakHour(int hour, long tokens) {}
}
