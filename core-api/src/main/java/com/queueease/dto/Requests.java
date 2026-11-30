package com.queueease.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalTime;

public final class Requests {

    private Requests() {
    }

    public record Register(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 180) String email,
            @Size(max = 32) String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            Long orgId
    ) {}

    public record Login(@NotBlank @Email String email, @NotBlank String password) {}

    public record Refresh(@NotBlank String refreshToken) {}

    public record Guest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 32) String phone,
            Long orgId
    ) {}

    public record Organization(
            @NotBlank @Size(max = 160) String name,
            @NotBlank String type,
            @Size(max = 255) String address,
            @NotBlank @Size(max = 64) String timezone,
            @NotNull LocalTime openTime,
            @NotNull LocalTime closeTime,
            @NotBlank @Size(max = 64) String workingDays,
            Boolean queueOpen
    ) {}

    public record Service(
            @NotNull Long orgId,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 8) String codePrefix,
            Integer avgServiceSeconds,
            Integer maxQueueSize,
            Boolean active
    ) {}

    public record Counter(
            @NotNull Long orgId,
            @NotBlank @Size(max = 80) String name,
            String status,
            Long staffUserId,
            java.util.List<Long> serviceIds
    ) {}

    public record Staff(
            @NotNull Long orgId,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 180) String email,
            @Size(max = 32) String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            Long counterId
    ) {}

    public record Settings(
            @NotNull Integer alertBeforeN,
            @NotNull Integer maxMissedCalls,
            @NotNull Integer recallIntervalSeconds,
            @NotNull Integer gracePeriodSeconds,
            @NotNull Integer priorityRatio,
            @NotNull LocalTime resetTime
    ) {}

    public record CreateToken(
            @NotNull Long orgId,
            @NotNull Long serviceId,
            @Size(max = 120) String customerName,
            @Size(max = 32) String customerPhone,
            @Email @Size(max = 180) String customerEmail,
            String priorityLevel,
            String type,
            String notifyChannel
    ) {}

    public record Transfer(@NotNull Long serviceId, Long counterId) {}

    public record Appointment(
            @NotNull Long orgId,
            @NotNull Long serviceId,
            @Size(max = 120) String customerName,
            @Size(max = 32) String customerPhone,
            @Email @Size(max = 180) String customerEmail,
            @NotNull Instant slotStart
    ) {}
}
