package com.queueease.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "notification_log")
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_id")
    private Long tokenId;

    @Column(nullable = false, length = 16)
    private String channel;

    @Column(nullable = false, length = 48)
    private String type;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(length = 500)
    private String error;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(columnDefinition = "text")
    private String payload;
}
