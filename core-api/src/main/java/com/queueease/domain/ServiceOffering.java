package com.queueease.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "services")
public class ServiceOffering {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "org_id")
    private Organization organization;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "code_prefix", nullable = false, length = 8)
    private String codePrefix;

    @Column(name = "avg_service_seconds", nullable = false)
    private int avgServiceSeconds = 300;

    @Column(name = "max_queue_size", nullable = false)
    private int maxQueueSize = 100;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
