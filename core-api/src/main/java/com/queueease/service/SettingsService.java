package com.queueease.service;

import com.queueease.domain.OrgSettings;
import com.queueease.domain.Organization;
import com.queueease.repo.SettingsRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

@Service
public class SettingsService {

    private final SettingsRepository settings;

    public SettingsService(SettingsRepository settings) {
        this.settings = settings;
    }

    public OrgSettings getOrDefault(long orgId) {
        return settings.findById(orgId).orElseGet(() -> defaults(orgId));
    }

    public OrgSettings require(long orgId) {
        return settings.findById(orgId).orElseGet(() -> settings.save(defaults(orgId)));
    }

    public LocalDate businessDate(Organization org) {
        OrgSettings values = getOrDefault(org.getId());
        return OrgCalendar.businessDate(Instant.now(), ZoneId.of(org.getTimezone()), values.getResetTime());
    }

    public static OrgSettings defaults(long orgId) {
        OrgSettings settings = new OrgSettings();
        settings.setOrgId(orgId);
        settings.setAlertBeforeN(3);
        settings.setMaxMissedCalls(3);
        settings.setRecallIntervalSeconds(60);
        settings.setGracePeriodSeconds(600);
        settings.setPriorityRatio(3);
        settings.setResetTime(LocalTime.MIDNIGHT);
        return settings;
    }
}
