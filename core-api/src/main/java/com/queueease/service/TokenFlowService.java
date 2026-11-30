package com.queueease.service;

import com.queueease.domain.Counter;
import com.queueease.domain.CounterStatus;
import com.queueease.domain.NotifyChannel;
import com.queueease.domain.OrgSettings;
import com.queueease.domain.Organization;
import com.queueease.domain.PriorityLevel;
import com.queueease.domain.QueueToken;
import com.queueease.domain.Role;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.TokenStatus;
import com.queueease.domain.TokenType;
import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.repo.CounterRepository;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.security.UserPrincipal;
import com.queueease.web.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class TokenFlowService {

    private static final List<TokenStatus> ACTIVE = List.of(TokenStatus.WAITING, TokenStatus.CALLED, TokenStatus.SERVING);

    private final ServiceOfferingRepository services;
    private final OrganizationRepository organizations;
    private final CounterRepository counters;
    private final QueueTokenRepository tokens;
    private final SettingsService settingsService;
    private final QueueRedisStore redis;
    private final TokenWriter writer;
    private final TokenEffects effects;
    private final QueueQueryService queueQuery;
    private final EventPublisher events;

    public TokenFlowService(
            ServiceOfferingRepository services,
            OrganizationRepository organizations,
            CounterRepository counters,
            QueueTokenRepository tokens,
            SettingsService settingsService,
            QueueRedisStore redis,
            TokenWriter writer,
            TokenEffects effects,
            QueueQueryService queueQuery,
            EventPublisher events
    ) {
        this.services = services;
        this.organizations = organizations;
        this.counters = counters;
        this.tokens = tokens;
        this.settingsService = settingsService;
        this.redis = redis;
        this.writer = writer;
        this.effects = effects;
        this.queueQuery = queueQuery;
        this.events = events;
    }

    public Views.Token create(Requests.CreateToken request, UserPrincipal principal) {
        ServiceOffering service = services.findWithOrg(request.serviceId())
                .orElseThrow(() -> Errors.notFound("Service not found"));
        Organization org = service.getOrganization();
        if (!org.getId().equals(request.orgId())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Service does not belong to this organization");
        }
        if (!service.isActive()) {
            throw Errors.conflict("SERVICE_INACTIVE", "This service is not accepting tokens");
        }
        assertOpen(org);
        if (principal.isStaffOrAdmin() && principal.getOrgId() != null && !principal.getOrgId().equals(org.getId())) {
            throw Errors.forbidden("You can only create tokens for your organization");
        }
        CustomerIdentity identity = identity(request, principal);
        PriorityLevel level = parseLevel(request.priorityLevel());
        TokenType type = parseType(request.type());
        if (type == TokenType.APPOINTMENT) {
            throw Errors.badRequest("VALIDATION_ERROR", "Appointment tokens are created from a booked slot");
        }
        if (level == PriorityLevel.EMERGENCY && !principal.isStaffOrAdmin()) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "PRIORITY_NOT_ALLOWED", "Only staff can issue an emergency token");
        }
        if (level == PriorityLevel.EMERGENCY || level == PriorityLevel.SENIOR) {
            type = TokenType.PRIORITY;
        }
        NotifyChannel channel = parseChannel(request.notifyChannel());
        if (channel == NotifyChannel.EMAIL && (identity.email == null || identity.email.isBlank())) {
            throw Errors.badRequest("VALIDATION_ERROR", "An email address is required for email alerts");
        }
        LocalDate date = settingsService.businessDate(org);
        if (tokens.countActive(identity.phone, service.getId(), date, ACTIVE) > 0) {
            throw Errors.conflict(
                    "DUPLICATE_ACTIVE_TOKEN",
                    "This phone already has an active token for " + service.getName() + "."
            );
        }
        for (int attempt = 0; attempt < 6; attempt++) {
            int number = redis.nextNumber(org.getId(), service.getId(), date);
            try {
                long id = writer.insert(new TokenWriter.NewToken(
                        org.getId(),
                        service.getId(),
                        identity.customerId,
                        identity.name,
                        identity.phone,
                        identity.email,
                        number,
                        level,
                        type,
                        channel,
                        date,
                        null,
                        null,
                        true
                ));
                return queueQuery.view(id, principal);
            } catch (DataIntegrityViolationException | TransientDataAccessException ex) {
                redis.ensureAtLeast(org.getId(), service.getId(), date, tokens.maxNumber(org.getId(), service.getId(), date));
            }
        }
        throw Errors.conflict("TOKEN_NUMBER_EXHAUSTED", "Could not allocate a unique token number. Please retry.");
    }

    public long issueAppointmentToken(
            long orgId,
            long serviceId,
            Long customerId,
            String name,
            String phone,
            String email,
            Instant slotStart,
            long appointmentId
    ) {
        ServiceOffering service = services.findWithOrg(serviceId).orElseThrow(() -> Errors.notFound("Service not found"));
        LocalDate date = settingsService.businessDate(service.getOrganization());
        for (int attempt = 0; attempt < 6; attempt++) {
            int number = redis.nextNumber(orgId, serviceId, date);
            try {
                return writer.insert(new TokenWriter.NewToken(
                        orgId,
                        serviceId,
                        customerId,
                        name,
                        phone,
                        email,
                        number,
                        PriorityLevel.NORMAL,
                        TokenType.APPOINTMENT,
                        email == null || email.isBlank() ? NotifyChannel.SMS : NotifyChannel.EMAIL,
                        date,
                        slotStart,
                        appointmentId,
                        true
                ));
            } catch (DataIntegrityViolationException | TransientDataAccessException ex) {
                redis.ensureAtLeast(orgId, serviceId, date, tokens.maxNumber(orgId, serviceId, date));
            }
        }
        throw Errors.conflict("TOKEN_NUMBER_EXHAUSTED", "Could not allocate a unique token number. Please retry.");
    }

    @Transactional
    public Views.Token callNext(long counterId, UserPrincipal principal) {
        Counter counter = loadCounter(counterId);
        assertOperate(counter, principal);
        if (counter.getStatus() == CounterStatus.PAUSED) {
            throw Errors.conflict("COUNTER_PAUSED", "This counter is paused");
        }
        if (counter.getStatus() == CounterStatus.CLOSED) {
            throw Errors.conflict("COUNTER_CLOSED", "This counter is closed");
        }
        if (!tokens.findActiveAtCounter(counterId, List.of(TokenStatus.CALLED, TokenStatus.SERVING)).isEmpty()) {
            throw Errors.conflict("COUNTER_BUSY", "Finish the current token before calling the next one");
        }
        Organization org = counter.getOrganization();
        LocalDate date = settingsService.businessDate(org);
        OrgSettings settings = settingsService.getOrDefault(org.getId());
        List<QueueSimulator.ServicePool> pools = new ArrayList<>();
        for (ServiceOffering service : counter.getServices()) {
            if (!service.isActive()) {
                continue;
            }
            List<QueueSimulator.Candidate> candidates = tokens
                    .findByServiceAndDateAndStatus(service.getId(), date, TokenStatus.WAITING)
                    .stream()
                    .filter(token -> token.getSteppedOutAt() == null)
                    .map(token -> new QueueSimulator.Candidate(
                            token.getId(),
                            service.getId(),
                            QueueSimulator.bandOf(token.getType(), token.getPriorityLevel()),
                            token.getCreatedAt(),
                            token.getSlotStart()
                    ))
                    .toList();
            pools.add(new QueueSimulator.ServicePool(
                    service.getId(),
                    redis.ratio(org.getId(), service.getId(), date),
                    candidates
            ));
        }
        QueueSimulator.Candidate chosen = QueueSimulator.pickNext(pools, settings.getPriorityRatio(), Instant.now());
        if (chosen == null) {
            throw Errors.conflict("QUEUE_EMPTY", "Nobody is waiting for this counter");
        }
        QueueToken token = tokens.lockById(chosen.id()).orElseThrow(() -> Errors.notFound("Token not found"));
        if (token.getStatus() != TokenStatus.WAITING || token.getSteppedOutAt() != null) {
            throw Errors.conflict("TOKEN_CHANGED", "That token changed. Call next again.");
        }
        token.setStatus(TokenStatus.CALLED);
        token.setCounter(counter);
        token.setCalledAt(Instant.now());
        token.setMissedCalls(0);
        token.setSteppedOutAt(null);
        redis.noteServed(org.getId(), token.getService().getId(), date, chosen.band());
        long tokenId = token.getId();
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_CALLED, true, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token serve(long tokenId, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (token.getStatus() != TokenStatus.CALLED) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "Only a called token can be marked as serving");
        }
        token.setStatus(TokenStatus.SERVING);
        token.setStartedAt(Instant.now());
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_SERVING, false, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token complete(long tokenId, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (token.getStatus() != TokenStatus.SERVING && token.getStatus() != TokenStatus.CALLED) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "Only a called or serving token can be completed");
        }
        Instant now = Instant.now();
        if (token.getStartedAt() == null) {
            token.setStartedAt(token.getCalledAt() == null ? now : token.getCalledAt());
        }
        token.setStatus(TokenStatus.COMPLETED);
        token.setCompletedAt(now);
        queueQuery.refreshAverage(token.getService());
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_COMPLETED, false, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token noShow(long tokenId, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (token.getStatus() != TokenStatus.CALLED && token.getStatus() != TokenStatus.SERVING) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "Only a called or serving token can be marked as a no-show");
        }
        token.setStatus(TokenStatus.NO_SHOW);
        token.setMissedCalls(token.getMissedCalls() + 1);
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_NO_SHOW, true, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token recall(long tokenId, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (token.getStatus() != TokenStatus.CALLED) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "Only a called token can be recalled");
        }
        OrgSettings settings = settingsService.getOrDefault(token.getOrganization().getId());
        NoShowPolicy.Decision decision = NoShowPolicy.manualRecall(token.getMissedCalls(), settings.getMaxMissedCalls());
        if (decision == NoShowPolicy.Decision.NO_SHOW) {
            token.setStatus(TokenStatus.NO_SHOW);
            token.setMissedCalls(token.getMissedCalls() + 1);
            AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_NO_SHOW, true, true, false));
        } else {
            token.setMissedCalls(token.getMissedCalls() + 1);
            token.setCalledAt(Instant.now());
            AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_CALLED, true, true, false));
        }
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token skip(long tokenId, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (!token.getStatus().isActive()) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "This token is already finished");
        }
        token.setStatus(TokenStatus.SKIPPED);
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_SKIPPED, false, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token transfer(long tokenId, Requests.Transfer request, UserPrincipal principal) {
        QueueToken token = lockOperational(tokenId, principal);
        if (!token.getStatus().isActive()) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "This token can no longer be transferred");
        }
        ServiceOffering target = services.findWithOrg(request.serviceId())
                .orElseThrow(() -> Errors.notFound("Service not found"));
        if (!target.getOrganization().getId().equals(token.getOrganization().getId())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Choose a service in the same organization");
        }
        if (!target.isActive()) {
            throw Errors.conflict("SERVICE_INACTIVE", "That service is not accepting tokens");
        }
        if (target.getId().equals(token.getService().getId())) {
            if (request.counterId() == null) {
                token.setCounter(null);
                token.setStatus(TokenStatus.WAITING);
                token.setCalledAt(null);
                token.setStartedAt(null);
                AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_TRANSFERRED, false, false, true));
                return queueQuery.view(tokenId, principal);
            }
            Counter counter = loadCounter(request.counterId());
            assertCounterHandles(counter, target.getId());
            token.setCounter(counter);
            if (token.getStatus() == TokenStatus.WAITING) {
                token.setStatus(TokenStatus.CALLED);
                token.setCalledAt(Instant.now());
                token.setMissedCalls(0);
            }
            AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_TRANSFERRED, true, true, false));
            return queueQuery.view(tokenId, principal);
        }
        token.setStatus(TokenStatus.TRANSFERRED);
        LocalDate date = settingsService.businessDate(target.getOrganization());
        long newId = allocateTransferred(token, target, date);
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_TRANSFERRED, false, true, false));
        return queueQuery.view(newId, principal);
    }

    @Transactional
    public Views.Token cancel(long tokenId, UserPrincipal principal) {
        QueueToken token = tokens.lockById(tokenId).orElseThrow(() -> Errors.notFound("Token not found"));
        assertCustomerOrStaff(token, principal);
        if (token.getStatus() != TokenStatus.WAITING && token.getStatus() != TokenStatus.CALLED) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "This token can no longer be cancelled");
        }
        token.setStatus(TokenStatus.CANCELLED);
        token.setSteppedOutAt(null);
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_CANCELLED, true, true, false));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Token stepOut(long tokenId, UserPrincipal principal) {
        QueueToken token = tokens.lockById(tokenId).orElseThrow(() -> Errors.notFound("Token not found"));
        assertCustomerOrStaff(token, principal);
        if (token.getStatus() != TokenStatus.WAITING) {
            throw Errors.conflict("TOKEN_NOT_ACTIVE", "You can step out only while the token is still waiting");
        }
        if (token.getSteppedOutAt() == null) {
            token.setSteppedOutAt(Instant.now());
        }
        long id = token.getId();
        AfterCommit.run(() -> effects.changed(id, QueueEvents.QUEUE_UPDATED, false, false, false));
        return queueQuery.view(id, principal);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Views.Token rejoin(long tokenId, UserPrincipal principal) {
        QueueToken token = tokens.lockById(tokenId).orElseThrow(() -> Errors.notFound("Token not found"));
        assertCustomerOrStaff(token, principal);
        if (token.getStatus() != TokenStatus.WAITING || token.getSteppedOutAt() == null) {
            throw Errors.conflict("TOKEN_NOT_STEPPED_OUT", "This token is not stepped out");
        }
        OrgSettings settings = settingsService.getOrDefault(token.getOrganization().getId());
        Instant deadline = token.getSteppedOutAt().plusSeconds(settings.getGracePeriodSeconds());
        if (Instant.now().isAfter(deadline)) {
            token.setStatus(TokenStatus.CANCELLED);
            token.setSteppedOutAt(null);
            AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.TOKEN_CANCELLED, true, true, false));
            throw Errors.conflict("GRACE_PERIOD_EXPIRED", "The grace period has expired and the token was cancelled");
        }
        token.setSteppedOutAt(null);
        AfterCommit.run(() -> effects.changed(tokenId, QueueEvents.QUEUE_UPDATED, false, false, true));
        return queueQuery.view(tokenId, principal);
    }

    @Transactional
    public Views.Counter setCounterStatus(long counterId, CounterStatus status, UserPrincipal principal) {
        Counter counter = loadCounter(counterId);
        assertOperate(counter, principal);
        counter.setStatus(status);
        long orgId = counter.getOrganization().getId();
        AfterCommit.run(() -> events.publish(
                QueueEvents.COUNTER_STATUS_CHANGED,
                orgId,
                null,
                null,
                counterId,
                null,
                status.name()
        ));
        return queueQuery.counter(counterId);
    }

    @Transactional
    public void sweepNoShows() {
        List<long[]> recalls = new ArrayList<>();
        List<Long> noShows = new ArrayList<>();
        for (QueueToken token : tokens.findCalledNotStarted()) {
            OrgSettings settings = settingsService.getOrDefault(token.getOrganization().getId());
            NoShowPolicy.Decision decision = NoShowPolicy.decide(
                    token.getMissedCalls(),
                    settings.getMaxMissedCalls(),
                    token.getCalledAt(),
                    Instant.now(),
                    settings.getRecallIntervalSeconds()
            );
            if (decision == NoShowPolicy.Decision.WAIT) {
                continue;
            }
            token.setMissedCalls(token.getMissedCalls() + 1);
            if (decision == NoShowPolicy.Decision.NO_SHOW) {
                token.setStatus(TokenStatus.NO_SHOW);
                noShows.add(token.getId());
            } else {
                token.setCalledAt(Instant.now());
                recalls.add(new long[]{token.getId()});
            }
        }
        AfterCommit.run(() -> {
            for (long[] recall : recalls) {
                effects.changed(recall[0], QueueEvents.TOKEN_CALLED, true, true, false);
            }
            for (Long id : noShows) {
                effects.changed(id, QueueEvents.TOKEN_NO_SHOW, true, true, false);
            }
        });
    }

    @Transactional
    public void expireStepOuts() {
        List<Long> cancelled = new ArrayList<>();
        for (QueueToken token : tokens.findSteppedOut()) {
            OrgSettings settings = settingsService.getOrDefault(token.getOrganization().getId());
            Instant deadline = token.getSteppedOutAt().plusSeconds(settings.getGracePeriodSeconds());
            if (Instant.now().isAfter(deadline)) {
                token.setStatus(TokenStatus.CANCELLED);
                token.setSteppedOutAt(null);
                cancelled.add(token.getId());
            }
        }
        AfterCommit.run(() -> {
            for (Long id : cancelled) {
                effects.changed(id, QueueEvents.TOKEN_CANCELLED, true, true, false);
            }
        });
    }

    @Transactional
    public int closePreviousBusinessDay(long orgId) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> Errors.notFound("Organization not found"));
        LocalDate today = settingsService.businessDate(org);
        List<QueueToken> stale = tokens.findBeforeDate(orgId, today, List.of(TokenStatus.WAITING, TokenStatus.CALLED));
        List<Long> ids = new ArrayList<>();
        for (QueueToken token : stale) {
            token.setStatus(TokenStatus.CANCELLED);
            token.setSteppedOutAt(null);
            ids.add(token.getId());
        }
        AfterCommit.run(() -> {
            for (Long id : ids) {
                effects.changed(id, QueueEvents.TOKEN_CANCELLED, true, true, false);
            }
        });
        return ids.size();
    }

    private long allocateTransferred(QueueToken token, ServiceOffering target, LocalDate date) {
        for (int attempt = 0; attempt < 6; attempt++) {
            int number = redis.nextNumber(target.getOrganization().getId(), target.getId(), date);
            try {
                return writer.insert(new TokenWriter.NewToken(
                        target.getOrganization().getId(),
                        target.getId(),
                        token.getCustomer() == null ? null : token.getCustomer().getId(),
                        token.getCustomerName(),
                        token.getCustomerPhone(),
                        token.getCustomerEmail(),
                        number,
                        token.getPriorityLevel(),
                        token.getType() == TokenType.APPOINTMENT ? TokenType.APPOINTMENT : token.getType(),
                        token.getNotifyChannel(),
                        date,
                        token.getSlotStart(),
                        token.getAppointmentId(),
                        true
                ));
            } catch (DataIntegrityViolationException | TransientDataAccessException ex) {
                redis.ensureAtLeast(
                        target.getOrganization().getId(),
                        target.getId(),
                        date,
                        tokens.maxNumber(target.getOrganization().getId(), target.getId(), date)
                );
            }
        }
        throw Errors.conflict("TOKEN_NUMBER_EXHAUSTED", "Could not allocate a unique token number. Please retry.");
    }

    private QueueToken lockOperational(long tokenId, UserPrincipal principal) {
        QueueToken token = tokens.lockById(tokenId).orElseThrow(() -> Errors.notFound("Token not found"));
        if (!principal.isStaffOrAdmin()) {
            throw Errors.forbidden("Staff access is required");
        }
        if (principal.getOrgId() != null && !principal.getOrgId().equals(token.getOrganization().getId())) {
            throw Errors.forbidden("You cannot operate a token from another organization");
        }
        return token;
    }

    private void assertCustomerOrStaff(QueueToken token, UserPrincipal principal) {
        if (principal.isStaffOrAdmin()) {
            if (principal.getOrgId() != null && !principal.getOrgId().equals(token.getOrganization().getId())) {
                throw Errors.forbidden("You cannot change a token from another organization");
            }
            return;
        }
        boolean phoneMatch = principal.getPhone() != null && principal.getPhone().equals(token.getCustomerPhone());
        boolean idMatch = principal.getId() != null && token.getCustomer() != null
                && principal.getId().equals(token.getCustomer().getId());
        if (!phoneMatch && !idMatch) {
            throw Errors.forbidden("You cannot change this token");
        }
    }

    private void assertOperate(Counter counter, UserPrincipal principal) {
        Long orgId = counter.getOrganization().getId();
        if (principal.getRole() == Role.ADMIN) {
            if (principal.getOrgId() != null && !principal.getOrgId().equals(orgId)) {
                throw Errors.forbidden("You cannot operate a counter in another organization");
            }
            return;
        }
        if (principal.getRole() != Role.STAFF || principal.getOrgId() == null || !principal.getOrgId().equals(orgId)) {
            throw Errors.forbidden("You cannot operate this counter");
        }
        if (counter.getStaffUser() != null && !counter.getStaffUser().getId().equals(principal.getId())) {
            throw Errors.forbidden("This counter is assigned to another staff member");
        }
    }

    private Counter loadCounter(long counterId) {
        Counter counter = counters.findById(counterId).orElseThrow(() -> Errors.notFound("Counter not found"));
        counter.getServices().size();
        counter.getOrganization().getId();
        if (counter.getStaffUser() != null) {
            counter.getStaffUser().getId();
        }
        return counter;
    }

    private void assertCounterHandles(Counter counter, long serviceId) {
        boolean handles = counter.getServices().stream().anyMatch(service -> service.getId().equals(serviceId));
        if (!handles) {
            throw Errors.badRequest("VALIDATION_ERROR", "That counter does not handle this service");
        }
        if (counter.getStatus() == CounterStatus.CLOSED) {
            throw Errors.conflict("COUNTER_CLOSED", "That counter is closed");
        }
    }

    private void assertOpen(Organization org) {
        ZonedDateTime now = Instant.now().atZone(ZoneId.of(org.getTimezone()));
        OrgCalendar.ClosedReason reason = OrgCalendar.check(
                org.isQueueOpen(),
                org.getOpenTime(),
                org.getCloseTime(),
                org.getWorkingDays(),
                now.toLocalTime(),
                now.getDayOfWeek()
        );
        if (reason == OrgCalendar.ClosedReason.QUEUE_CLOSED) {
            throw Errors.conflict("QUEUE_CLOSED", "The queue is closed");
        }
        if (reason == OrgCalendar.ClosedReason.OUTSIDE_WORKING_HOURS) {
            throw Errors.conflict("OUTSIDE_WORKING_HOURS", "Tokens are only issued during working hours");
        }
    }

    private CustomerIdentity identity(Requests.CreateToken request, UserPrincipal principal) {
        if (principal.isStaffOrAdmin()) {
            if (request.customerName() == null || request.customerName().isBlank()
                    || request.customerPhone() == null || request.customerPhone().isBlank()) {
                throw Errors.badRequest("VALIDATION_ERROR", "Customer name and phone are required");
            }
            return new CustomerIdentity(
                    null,
                    request.customerName().trim(),
                    Phones.normalize(request.customerPhone()),
                    blankToNull(request.customerEmail())
            );
        }
        String phone = principal.getPhone() != null ? principal.getPhone() : Phones.normalize(request.customerPhone());
        if (request.customerPhone() != null && !request.customerPhone().isBlank()
                && !Phones.normalize(request.customerPhone()).equals(phone)) {
            throw Errors.forbidden("Use the phone number on your session");
        }
        if (phone == null || phone.isBlank()) {
            throw Errors.badRequest("VALIDATION_ERROR", "A phone number is required");
        }
        String name = request.customerName() == null || request.customerName().isBlank()
                ? principal.getName()
                : request.customerName().trim();
        if (name == null || name.isBlank()) {
            throw Errors.badRequest("VALIDATION_ERROR", "A name is required");
        }
        String email = blankToNull(request.customerEmail());
        if (email == null) {
            email = principal.getEmail();
        }
        Long customerId = principal.getRole() == Role.CUSTOMER ? principal.getId() : null;
        return new CustomerIdentity(customerId, name, phone, email);
    }

    private static PriorityLevel parseLevel(String raw) {
        if (raw == null || raw.isBlank() || "PRIORITY".equalsIgnoreCase(raw)) {
            return raw != null && raw.equalsIgnoreCase("PRIORITY") ? PriorityLevel.SENIOR : PriorityLevel.NORMAL;
        }
        try {
            return PriorityLevel.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw Errors.badRequest("VALIDATION_ERROR", "priorityLevel must be NORMAL, SENIOR, or EMERGENCY");
        }
    }

    private static TokenType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return TokenType.NORMAL;
        }
        try {
            return TokenType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw Errors.badRequest("VALIDATION_ERROR", "type must be NORMAL, PRIORITY, or APPOINTMENT");
        }
    }

    private static NotifyChannel parseChannel(String raw) {
        if (raw == null || raw.isBlank()) {
            return NotifyChannel.SMS;
        }
        try {
            return NotifyChannel.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw Errors.badRequest("VALIDATION_ERROR", "notifyChannel must be SMS or EMAIL");
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record CustomerIdentity(Long customerId, String name, String phone, String email) {}
}
