package com.queueease.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tokens")
public class QueueToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "org_id")
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id")
    private ServiceOffering service;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counter_id")
    private Counter counter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private UserAccount customer;

    @Column(name = "customer_name", nullable = false, length = 120)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 32)
    private String customerPhone;

    @Column(name = "customer_email", length = 180)
    private String customerEmail;

    @Column(name = "token_number", nullable = false)
    private int tokenNumber;

    @Column(name = "display_code", nullable = false, length = 16)
    private String displayCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_level", nullable = false, length = 16)
    private PriorityLevel priorityLevel = PriorityLevel.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private TokenType type = TokenType.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TokenStatus status = TokenStatus.WAITING;

    @Column(name = "missed_calls", nullable = false)
    private int missedCalls;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "called_at")
    private Instant calledAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "stepped_out_at")
    private Instant steppedOutAt;

    @Column(name = "alert_sent", nullable = false)
    private boolean alertSent;

    @Enumerated(EnumType.STRING)
    @Column(name = "notify_channel", nullable = false, length = 16)
    private NotifyChannel notifyChannel = NotifyChannel.SMS;

    @Column(name = "slot_start")
    private Instant slotStart;

    @Column(name = "appointment_id")
    private Long appointmentId;
}
