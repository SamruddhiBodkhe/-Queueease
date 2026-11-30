package com.queueease.service;

import com.queueease.domain.OrgSettings;
import com.queueease.domain.QueueToken;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.TokenStatus;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

@Service
public class AlertScanner {

    private final ServiceOfferingRepository services;
    private final QueueTokenRepository tokens;
    private final QueueQueryService queueQuery;
    private final SettingsService settingsService;
    private final NotificationPublisher notifications;

    public AlertScanner(
            ServiceOfferingRepository services,
            QueueTokenRepository tokens,
            QueueQueryService queueQuery,
            SettingsService settingsService,
            NotificationPublisher notifications
    ) {
        this.services = services;
        this.tokens = tokens;
        this.queueQuery = queueQuery;
        this.settingsService = settingsService;
        this.notifications = notifications;
    }

    @Transactional
    public void scan(long serviceId, LocalDate date) {
        ServiceOffering service = services.findWithOrg(serviceId).orElse(null);
        if (service == null) {
            return;
        }
        OrgSettings settings = settingsService.getOrDefault(service.getOrganization().getId());
        Map<Long, Integer> positions = queueQuery.positions(serviceId, date);
        for (QueueToken token : tokens.findByServiceAndDateAndStatus(serviceId, date, TokenStatus.WAITING)) {
            if (token.getSteppedOutAt() != null) {
                continue;
            }
            Integer ahead = positions.get(token.getId());
            if (ahead == null) {
                continue;
            }
            if (ahead > 0 && ahead <= settings.getAlertBeforeN() && !token.isAlertSent()) {
                token.setAlertSent(true);
                notifications.send(token, "ALMOST_DUE", ahead);
            } else if (ahead > settings.getAlertBeforeN() && token.isAlertSent()) {
                token.setAlertSent(false);
            }
        }
    }
}
