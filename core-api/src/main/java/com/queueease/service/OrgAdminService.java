package com.queueease.service;

import com.queueease.domain.Counter;
import com.queueease.domain.CounterStatus;
import com.queueease.domain.OrgSettings;
import com.queueease.domain.OrgType;
import com.queueease.domain.Organization;
import com.queueease.domain.Role;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.UserAccount;
import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.repo.CounterRepository;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.RefreshTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.repo.SettingsRepository;
import com.queueease.repo.UserAccountRepository;
import com.queueease.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;

@Service
public class OrgAdminService {

    private final OrganizationRepository organizations;
    private final ServiceOfferingRepository services;
    private final CounterRepository counters;
    private final UserAccountRepository users;
    private final SettingsRepository settings;
    private final QueueTokenRepository tokens;
    private final SettingsService settingsService;
    private final QueueQueryService queueQuery;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokens;

    public OrgAdminService(
            OrganizationRepository organizations,
            ServiceOfferingRepository services,
            CounterRepository counters,
            UserAccountRepository users,
            SettingsRepository settings,
            QueueTokenRepository tokens,
            SettingsService settingsService,
            QueueQueryService queueQuery,
            PasswordEncoder passwordEncoder,
            RefreshTokenRepository refreshTokens
    ) {
        this.organizations = organizations;
        this.services = services;
        this.counters = counters;
        this.users = users;
        this.settings = settings;
        this.tokens = tokens;
        this.settingsService = settingsService;
        this.queueQuery = queueQuery;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
    }

    @Transactional(readOnly = true)
    public List<Views.Organization> listOrganizations() {
        return organizations.findAll().stream().map(this::toOrg).toList();
    }

    @Transactional(readOnly = true)
    public Views.Organization organization(long id) {
        return toOrg(requireOrg(id));
    }

    @Transactional
    public Views.Organization createOrganization(Requests.Organization request) {
        Organization org = new Organization();
        apply(org, request);
        organizations.saveAndFlush(org);
        settings.save(SettingsService.defaults(org.getId()));
        return toOrg(org);
    }

    @Transactional
    public Views.Organization updateOrganization(long id, Requests.Organization request) {
        Organization org = requireOrg(id);
        apply(org, request);
        return toOrg(org);
    }

    @Transactional
    public void deleteOrganization(long id) {
        Organization org = requireOrg(id);
        if (!services.findByOrganizationIdOrderByNameAsc(id).isEmpty()
                || !counters.findByOrganizationIdOrderByNameAsc(id).isEmpty()
                || !users.findByOrganizationId(id).isEmpty()) {
            throw Errors.conflict("ORG_NOT_EMPTY", "Remove services, counters, and users before deleting the organization");
        }
        settings.deleteById(org.getId());
        organizations.delete(org);
    }

    @Transactional(readOnly = true)
    public Views.Settings getSettings(long orgId) {
        requireOrg(orgId);
        return toSettings(settingsService.require(orgId));
    }

    @Transactional
    public Views.Settings updateSettings(long orgId, Requests.Settings request) {
        requireOrg(orgId);
        if (request.alertBeforeN() < 1 || request.maxMissedCalls() < 1 || request.priorityRatio() < 1) {
            throw Errors.badRequest("VALIDATION_ERROR", "Alert threshold, missed calls, and priority ratio must be at least 1");
        }
        if (request.recallIntervalSeconds() < 15 || request.gracePeriodSeconds() < 0) {
            throw Errors.badRequest("VALIDATION_ERROR", "Recall interval must be at least 15 seconds");
        }
        OrgSettings stored = settingsService.require(orgId);
        stored.setAlertBeforeN(request.alertBeforeN());
        stored.setMaxMissedCalls(request.maxMissedCalls());
        stored.setRecallIntervalSeconds(request.recallIntervalSeconds());
        stored.setGracePeriodSeconds(request.gracePeriodSeconds());
        stored.setPriorityRatio(request.priorityRatio());
        stored.setResetTime(request.resetTime());
        return toSettings(stored);
    }

    @Transactional(readOnly = true)
    public List<Views.Service> listServices(long orgId, boolean publicView) {
        requireOrg(orgId);
        List<ServiceOffering> rows = publicView
                ? services.findByOrganizationIdAndActiveTrueOrderByNameAsc(orgId)
                : services.findByOrganizationIdOrderByNameAsc(orgId);
        return rows.stream().map(service -> toService(service, publicView)).toList();
    }

    @Transactional
    public Views.Service createService(Requests.Service request) {
        Organization org = requireOrg(request.orgId());
        ServiceOffering service = new ServiceOffering();
        service.setOrganization(org);
        apply(service, request);
        services.save(service);
        return toService(service, false);
    }

    @Transactional
    public Views.Service updateService(long id, Requests.Service request) {
        ServiceOffering service = services.findWithOrg(id).orElseThrow(() -> Errors.notFound("Service not found"));
        if (!service.getOrganization().getId().equals(request.orgId())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Service does not belong to this organization");
        }
        apply(service, request);
        return toService(service, false);
    }

    @Transactional
    public void deleteService(long id) {
        ServiceOffering service = services.findById(id).orElseThrow(() -> Errors.notFound("Service not found"));
        if (tokens.countByServiceId(id) > 0) {
            throw Errors.conflict("SERVICE_IN_USE", "This service already has tokens and cannot be deleted");
        }
        long orgId = service.getOrganization().getId();
        for (Counter counter : counters.findServingService(orgId, id)) {
            counter.getServices().removeIf(item -> item.getId().equals(id));
        }
        services.delete(service);
    }

    @Transactional
    public Views.Counter createCounter(Requests.Counter request) {
        Counter counter = new Counter();
        counter.setOrganization(requireOrg(request.orgId()));
        apply(counter, request);
        counters.save(counter);
        return queueQuery.counter(counter.getId());
    }

    @Transactional
    public Views.Counter updateCounter(long id, Requests.Counter request) {
        Counter counter = counters.findById(id).orElseThrow(() -> Errors.notFound("Counter not found"));
        if (!counter.getOrganization().getId().equals(request.orgId())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Counter does not belong to this organization");
        }
        counter.getServices().size();
        apply(counter, request);
        return queueQuery.counter(counter.getId());
    }

    @Transactional
    public void deleteCounter(long id) {
        Counter counter = counters.findById(id).orElseThrow(() -> Errors.notFound("Counter not found"));
        if (tokens.countByCounterId(id) > 0) {
            throw Errors.conflict("COUNTER_IN_USE", "This counter already has tokens and cannot be deleted");
        }
        counters.delete(counter);
    }

    @Transactional(readOnly = true)
    public List<Views.Staff> listStaff(long orgId) {
        requireOrg(orgId);
        return users.findByOrganizationIdAndRole(orgId, Role.STAFF).stream()
                .map(user -> new Views.Staff(user.getId(), orgId, user.getName(), user.getEmail(), user.getPhone()))
                .toList();
    }

    @Transactional
    public Views.Staff createStaff(Requests.Staff request, UserPrincipal admin) {
        if (admin.getOrgId() != null && !admin.getOrgId().equals(request.orgId())) {
            throw Errors.forbidden("You can only add staff to your organization");
        }
        Organization org = requireOrg(request.orgId());
        if (users.findByEmailIgnoreCase(request.email().trim()).isPresent()) {
            throw Errors.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        UserAccount user = new UserAccount();
        user.setOrganization(org);
        user.setName(request.name().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPhone(request.phone() == null ? null : Phones.normalize(request.phone()));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.STAFF);
        users.save(user);
        if (request.counterId() != null) {
            Counter counter = counters.findById(request.counterId()).orElseThrow(() -> Errors.notFound("Counter not found"));
            if (!counter.getOrganization().getId().equals(org.getId())) {
                throw Errors.badRequest("VALIDATION_ERROR", "Counter does not belong to this organization");
            }
            counter.setStaffUser(user);
        }
        return new Views.Staff(user.getId(), org.getId(), user.getName(), user.getEmail(), user.getPhone());
    }

    @Transactional
    public void deleteStaff(long id, UserPrincipal admin) {
        UserAccount user = users.findById(id).orElseThrow(() -> Errors.notFound("Staff member not found"));
        if (user.getRole() != Role.STAFF) {
            throw Errors.badRequest("VALIDATION_ERROR", "Only a staff account can be deleted here");
        }
        Long orgId = user.getOrganization() == null ? null : user.getOrganization().getId();
        if (admin.getOrgId() != null && (orgId == null || !admin.getOrgId().equals(orgId))) {
            throw Errors.forbidden("You can only remove staff in your organization");
        }
        for (Counter counter : counters.findByStaffUserId(id)) {
            counter.setStaffUser(null);
        }
        refreshTokens.deleteByUser_Id(id);
        users.delete(user);
    }

    private void apply(Organization org, Requests.Organization request) {
        try {
            ZoneId.of(request.timezone().trim());
        } catch (Exception ex) {
            throw Errors.badRequest("VALIDATION_ERROR", "Timezone is not a valid IANA id");
        }
        OrgType type;
        try {
            type = OrgType.valueOf(request.type().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw Errors.badRequest("VALIDATION_ERROR", "type must be CLINIC, BANK, or OFFICE");
        }
        if (!request.closeTime().isAfter(request.openTime()) && !request.openTime().isAfter(request.closeTime())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Open and close times must differ");
        }
        org.setName(request.name().trim());
        org.setType(type);
        org.setAddress(request.address());
        org.setTimezone(request.timezone().trim());
        org.setOpenTime(request.openTime());
        org.setCloseTime(request.closeTime());
        org.setWorkingDays(request.workingDays().trim().toUpperCase());
        org.setQueueOpen(request.queueOpen() == null || request.queueOpen());
    }

    private void apply(ServiceOffering service, Requests.Service request) {
        int average = request.avgServiceSeconds() == null ? 300 : request.avgServiceSeconds();
        int max = request.maxQueueSize() == null ? 100 : request.maxQueueSize();
        if (average < 30 || max < 1) {
            throw Errors.badRequest("VALIDATION_ERROR", "Average service time must be at least 30 seconds and the queue must allow at least one token");
        }
        String prefix = request.codePrefix().trim().toUpperCase();
        if (!prefix.matches("[A-Z0-9]{1,8}")) {
            throw Errors.badRequest("VALIDATION_ERROR", "Service prefix must be 1-8 letters or digits");
        }
        service.setName(request.name().trim());
        service.setCodePrefix(prefix);
        service.setAvgServiceSeconds(average);
        service.setMaxQueueSize(max);
        service.setActive(request.active() == null || request.active());
    }

    private void apply(Counter counter, Requests.Counter request) {
        CounterStatus status = CounterStatus.ACTIVE;
        if (request.status() != null && !request.status().isBlank()) {
            try {
                status = CounterStatus.valueOf(request.status().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw Errors.badRequest("VALIDATION_ERROR", "status must be ACTIVE, PAUSED, or CLOSED");
            }
        }
        counter.setName(request.name().trim());
        counter.setStatus(status);
        if (request.staffUserId() == null) {
            counter.setStaffUser(null);
        } else {
            UserAccount staff = users.findById(request.staffUserId()).orElseThrow(() -> Errors.notFound("Staff user not found"));
            if (staff.getRole() != Role.STAFF || staff.getOrganization() == null
                    || !staff.getOrganization().getId().equals(counter.getOrganization().getId())) {
                throw Errors.badRequest("VALIDATION_ERROR", "Assign a staff user from this organization");
            }
            counter.setStaffUser(staff);
        }
        counter.getServices().clear();
        if (request.serviceIds() != null) {
            for (Long serviceId : new HashSet<>(request.serviceIds())) {
                ServiceOffering service = services.findById(serviceId).orElseThrow(() -> Errors.notFound("Service not found"));
                if (!service.getOrganization().getId().equals(counter.getOrganization().getId())) {
                    throw Errors.badRequest("VALIDATION_ERROR", "Service does not belong to this organization");
                }
                counter.getServices().add(service);
            }
        }
    }

    private Organization requireOrg(long id) {
        return organizations.findById(id).orElseThrow(() -> Errors.notFound("Organization not found"));
    }

    private Views.Organization toOrg(Organization org) {
        return new Views.Organization(
                org.getId(),
                org.getName(),
                org.getType().name(),
                org.getAddress(),
                org.getTimezone(),
                org.getOpenTime(),
                org.getCloseTime(),
                org.getWorkingDays(),
                org.isQueueOpen()
        );
    }

    private Views.Service toService(ServiceOffering service, boolean withEstimate) {
        Integer estimate = withEstimate ? queueQuery.estimateForNew(service.getId()) : null;
        return new Views.Service(
                service.getId(),
                service.getOrganization().getId(),
                service.getName(),
                service.getCodePrefix(),
                service.getAvgServiceSeconds(),
                service.getMaxQueueSize(),
                service.isActive(),
                estimate
        );
    }

    private Views.Settings toSettings(OrgSettings stored) {
        return new Views.Settings(
                stored.getOrgId(),
                stored.getAlertBeforeN(),
                stored.getMaxMissedCalls(),
                stored.getRecallIntervalSeconds(),
                stored.getGracePeriodSeconds(),
                stored.getPriorityRatio(),
                stored.getResetTime()
        );
    }
}
