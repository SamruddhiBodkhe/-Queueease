package com.queueease.scheduler;

import com.queueease.domain.Organization;
import com.queueease.domain.OrgSettings;
import com.queueease.repo.OrganizationRepository;
import com.queueease.service.AppointmentSweep;
import com.queueease.service.QueueRedisStore;
import com.queueease.service.QueueWarmup;
import com.queueease.service.SettingsService;
import com.queueease.service.TokenFlowService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Component
public class QueueMaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(QueueMaintenanceScheduler.class);

    private final QueueRedisStore redis;
    private final TokenFlowService tokenFlow;
    private final AppointmentSweep appointments;
    private final OrganizationRepository organizations;
    private final SettingsService settingsService;
    private final QueueWarmup warmup;

    public QueueMaintenanceScheduler(
            QueueRedisStore redis,
            TokenFlowService tokenFlow,
            AppointmentSweep appointments,
            OrganizationRepository organizations,
            SettingsService settingsService,
            QueueWarmup warmup
    ) {
        this.redis = redis;
        this.tokenFlow = tokenFlow;
        this.appointments = appointments;
        this.organizations = organizations;
        this.settingsService = settingsService;
        this.warmup = warmup;
    }

    @Scheduled(fixedDelay = 15000)
    public void noShows() {
        if (redis.tryLock("sweep-noshow", Duration.ofSeconds(12))) {
            tokenFlow.sweepNoShows();
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void stepOutsAndAppointments() {
        if (redis.tryLock("sweep-stepout", Duration.ofSeconds(20))) {
            tokenFlow.expireStepOuts();
        }
        if (redis.tryLock("sweep-appointments", Duration.ofSeconds(20))) {
            appointments.mergeDue();
        }
    }

    @Scheduled(fixedDelay = 60000)
    public void resetAndReconcile() {
        for (Organization org : organizations.findAll()) {
            try {
                OrgSettings settings = settingsService.getOrDefault(org.getId());
                ZonedDateTime local = Instant.now().atZone(ZoneId.of(org.getTimezone()));
                if (!local.toLocalTime().isBefore(settings.getResetTime())) {
                    LocalDate businessDate = settingsService.businessDate(org);
                    if (redis.tryLock("reset:" + org.getId() + ":" + businessDate, Duration.ofHours(30))) {
                        int closed = tokenFlow.closePreviousBusinessDay(org.getId());
                        log.info("daily reset org={} closed={}", org.getId(), closed);
                    }
                }
                if (redis.tryLock("reconcile:" + org.getId(), Duration.ofSeconds(50))) {
                    warmup.reconcile(org);
                }
            } catch (RuntimeException ex) {
                log.error("maintenance failed org={}", org.getId(), ex);
            }
        }
    }
}
