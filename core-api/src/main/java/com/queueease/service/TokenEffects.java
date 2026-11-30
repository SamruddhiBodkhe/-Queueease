package com.queueease.service;

import com.queueease.domain.QueueToken;
import com.queueease.domain.TokenStatus;
import com.queueease.repo.QueueTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenEffects {

    private static final Logger log = LoggerFactory.getLogger(TokenEffects.class);

    private final QueueTokenRepository tokens;
    private final QueueRedisStore redis;
    private final EventPublisher events;
    private final NotificationPublisher notifications;
    private final AlertScanner alerts;

    public TokenEffects(
            QueueTokenRepository tokens,
            QueueRedisStore redis,
            EventPublisher events,
            NotificationPublisher notifications,
            AlertScanner alerts
    ) {
        this.tokens = tokens;
        this.redis = redis;
        this.events = events;
        this.notifications = notifications;
        this.alerts = alerts;
    }

    @Transactional
    public void created(long tokenId) {
        try {
            QueueToken token = tokens.findDetailed(tokenId).orElse(null);
            if (token == null) {
                return;
            }
            if (token.getStatus() == TokenStatus.WAITING) {
                redis.addWaiting(
                        token.getOrganization().getId(),
                        token.getService().getId(),
                        token.getServiceDate(),
                        token.getId(),
                        token.getCreatedAt()
                );
            }
            publish(token, QueueEvents.TOKEN_CREATED);
            if (token.getCustomerEmail() != null && !token.getCustomerEmail().isBlank()) {
                notifications.send(token, "TOKEN_BOOKED", null);
            }
            alerts.scan(token.getService().getId(), token.getServiceDate());
        } catch (RuntimeException ex) {
            log.error("token create side effects failed id={}", tokenId, ex);
        }
    }

    @Transactional
    public void changed(long tokenId, String event, boolean notify, boolean removeFromQueue, boolean addToQueue) {
        try {
            QueueToken token = tokens.findDetailed(tokenId).orElse(null);
            if (token == null) {
                return;
            }
            if (removeFromQueue) {
                redis.removeWaiting(
                        token.getOrganization().getId(),
                        token.getService().getId(),
                        token.getServiceDate(),
                        token.getId()
                );
            }
            if (addToQueue && token.getStatus() == TokenStatus.WAITING) {
                redis.addWaiting(
                        token.getOrganization().getId(),
                        token.getService().getId(),
                        token.getServiceDate(),
                        token.getId(),
                        token.getCreatedAt()
                );
            }
            publish(token, event);
            if (notify) {
                String type = QueueEvents.notificationType(event);
                if (type != null) {
                    notifications.send(token, type, null);
                }
            }
            if (token.getStatus() == TokenStatus.WAITING || removeFromQueue) {
                alerts.scan(token.getService().getId(), token.getServiceDate());
            }
        } catch (RuntimeException ex) {
            log.error("token side effects failed id={} event={}", tokenId, event, ex);
        }
    }

    private void publish(QueueToken token, String event) {
        Long counterId = token.getCounter() == null ? null : token.getCounter().getId();
        events.publish(
                event,
                token.getOrganization().getId(),
                token.getService().getId(),
                token.getId(),
                counterId,
                token.getDisplayCode(),
                null
        );
        events.publish(
                QueueEvents.QUEUE_UPDATED,
                token.getOrganization().getId(),
                token.getService().getId(),
                token.getId(),
                counterId,
                token.getDisplayCode(),
                null
        );
    }
}
