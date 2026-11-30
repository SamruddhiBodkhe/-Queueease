package com.queueease.service;

import com.queueease.domain.Organization;
import com.queueease.domain.QueueToken;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.TokenStatus;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Component
public class QueueWarmup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(QueueWarmup.class);

    private final OrganizationRepository organizations;
    private final ServiceOfferingRepository services;
    private final QueueTokenRepository tokens;
    private final SettingsService settingsService;
    private final QueueRedisStore redis;

    public QueueWarmup(
            OrganizationRepository organizations,
            ServiceOfferingRepository services,
            QueueTokenRepository tokens,
            SettingsService settingsService,
            QueueRedisStore redis
    ) {
        this.organizations = organizations;
        this.services = services;
        this.tokens = tokens;
        this.settingsService = settingsService;
        this.redis = redis;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Organization org : organizations.findAll()) {
            reconcile(org);
        }
    }

    public void reconcile(Organization org) {
        LocalDate date = settingsService.businessDate(org);
        for (ServiceOffering service : services.findByOrganizationIdOrderByNameAsc(org.getId())) {
            List<QueueToken> waiting = tokens.findByServiceAndDateAndStatus(service.getId(), date, TokenStatus.WAITING);
            List<long[]> rows = new ArrayList<>();
            for (QueueToken token : waiting) {
                rows.add(new long[]{token.getId(), token.getCreatedAt().toEpochMilli()});
            }
            redis.replaceWaiting(org.getId(), service.getId(), date, rows);
            redis.ensureAtLeast(org.getId(), service.getId(), date, tokens.maxNumber(org.getId(), service.getId(), date));
        }
        log.info("reconciled live queue org={} businessDate={}", org.getId(), date);
    }
}
