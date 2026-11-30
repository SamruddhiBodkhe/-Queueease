package com.queueease.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "settings")
public class OrgSettings {

    @Id
    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "alert_before_n", nullable = false)
    private int alertBeforeN = 3;

    @Column(name = "max_missed_calls", nullable = false)
    private int maxMissedCalls = 3;

    @Column(name = "recall_interval_seconds", nullable = false)
    private int recallIntervalSeconds = 60;

    @Column(name = "grace_period_seconds", nullable = false)
    private int gracePeriodSeconds = 600;

    @Column(name = "priority_ratio", nullable = false)
    private int priorityRatio = 3;

    @Column(name = "reset_time", nullable = false)
    private LocalTime resetTime = LocalTime.MIDNIGHT;
}
