package com.queueease.service;

import com.queueease.domain.Counter;
import com.queueease.domain.CounterStatus;
import com.queueease.domain.OrgSettings;
import com.queueease.domain.Organization;
import com.queueease.domain.QueueToken;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.TokenStatus;
import com.queueease.dto.Views;
import com.queueease.repo.CounterRepository;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.security.UserPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class QueueQueryService {

    private final QueueTokenRepository tokens;
    private final ServiceOfferingRepository services;
    private final CounterRepository counters;
    private final OrganizationRepository organizations;
    private final SettingsService settingsService;
    private final QueueRedisStore redis;

    public QueueQueryService(
            QueueTokenRepository tokens,
            ServiceOfferingRepository services,
            CounterRepository counters,
            OrganizationRepository organizations,
            SettingsService settingsService,
            QueueRedisStore redis
    ) {
        this.tokens = tokens;
        this.services = services;
        this.counters = counters;
        this.organizations = organizations;
        this.settingsService = settingsService;
        this.redis = redis;
    }

    @Transactional(readOnly = true)
    public Views.Token view(long id, UserPrincipal viewer) {
        QueueToken token = tokens.findDetailed(id).orElseThrow(() -> Errors.notFound("Token not found"));
        assertCanView(token, viewer);
        boolean showPhone = viewer != null && (viewer.isStaffOrAdmin() || owns(token, viewer));
        return toView(token, showPhone);
    }

    @Transactional(readOnly = true)
    public Views.QueueSnapshot snapshot(long serviceId, boolean includeNames) {
        ServiceOffering service = services.findWithOrg(serviceId).orElseThrow(() -> Errors.notFound("Service not found"));
        LocalDate date = settingsService.businessDate(service.getOrganization());
        PlannedQueue planned = plan(service, date, false);
        List<Views.QueueEntry> entries = new ArrayList<>();
        Map<Long, QueueToken> byId = index(planned.waiting());
        for (int i = 0; i < planned.order().size(); i++) {
            QueueToken token = byId.get(planned.order().get(i).id());
            if (token == null) {
                continue;
            }
            entries.add(new Views.QueueEntry(
                    token.getId(),
                    token.getDisplayCode(),
                    token.getStatus().name(),
                    token.getType().name(),
                    token.getPriorityLevel().name(),
                    i,
                    WaitTimeEstimator.estimateWaitSeconds(i, planned.averageSeconds(), planned.activeCounters()),
                    includeNames ? token.getCustomerName() : null
            ));
        }
        int aheadForNew = indexOf(planWithNewcomer(service, date), Long.MAX_VALUE);
        return new Views.QueueSnapshot(
                service.getId(),
                service.getName(),
                service.getCodePrefix(),
                planned.nowServing(),
                entries.size(),
                planned.activeCounters(),
                planned.averageSeconds(),
                WaitTimeEstimator.estimateWaitSeconds(Math.max(aheadForNew, 0), planned.averageSeconds(), planned.activeCounters()),
                Instant.now(),
                entries
        );
    }

    @Transactional(readOnly = true)
    public Views.Display display(long orgId) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> Errors.notFound("Organization not found"));
        List<Counter> counterList = counters.findDetailedByOrg(orgId);
        counterList.sort(Comparator.comparing(Counter::getName));
        LocalDate date = settingsService.businessDate(org);
        List<Views.DisplayCounter> cards = new ArrayList<>();
        List<Views.DisplayToken> nextUp = new ArrayList<>();
        int waitSum = 0;
        int waitSamples = 0;
        for (Counter counter : counterList) {
            QueueToken current = currentToken(counter.getId());
            cards.add(new Views.DisplayCounter(
                    counter.getId(),
                    counter.getName(),
                    counter.getStatus().name(),
                    current == null ? null : current.getDisplayCode(),
                    current == null ? null : current.getService().getName(),
                    current == null ? null : current.getPriorityLevel().name()
            ));
        }
        for (ServiceOffering service : services.findByOrganizationIdAndActiveTrueOrderByNameAsc(orgId)) {
            PlannedQueue planned = plan(service, date, false);
            Map<Long, QueueToken> byId = index(planned.waiting());
            for (int i = 0; i < planned.order().size() && i < 4; i++) {
                QueueToken token = byId.get(planned.order().get(i).id());
                if (token == null) {
                    continue;
                }
                nextUp.add(new Views.DisplayToken(
                        token.getDisplayCode(),
                        service.getName(),
                        token.getPriorityLevel().name(),
                        token.getType().name()
                ));
                waitSum += WaitTimeEstimator.estimateWaitSeconds(i, planned.averageSeconds(), planned.activeCounters());
                waitSamples++;
            }
        }
        if (nextUp.size() > 8) {
            nextUp = nextUp.subList(0, 8);
        }
        return new Views.Display(
                org.getId(),
                org.getName(),
                org.getTimezone(),
                org.isQueueOpen(),
                waitSamples == 0 ? 0 : waitSum / waitSamples,
                Instant.now(),
                cards,
                nextUp
        );
    }

    @Transactional(readOnly = true)
    public List<Views.Counter> counterBoard(long orgId) {
        List<Counter> counterList = counters.findDetailedByOrg(orgId);
        counterList.sort(Comparator.comparing(Counter::getName));
        return counterList.stream().map(this::toCounter).toList();
    }

    @Transactional(readOnly = true)
    public Views.Counter counter(long counterId) {
        Counter counter = counters.findById(counterId).orElseThrow(() -> Errors.notFound("Counter not found"));
        counter.getServices().size();
        if (counter.getStaffUser() != null) {
            counter.getStaffUser().getName();
        }
        counter.getOrganization().getId();
        return toCounter(counter);
    }

    @Transactional(readOnly = true)
    public Map<Long, Integer> positions(long serviceId, LocalDate date) {
        ServiceOffering service = services.findWithOrg(serviceId).orElseThrow(() -> Errors.notFound("Service not found"));
        PlannedQueue planned = plan(service, date, false);
        Map<Long, Integer> positions = new HashMap<>();
        for (int i = 0; i < planned.order().size(); i++) {
            positions.put(planned.order().get(i).id(), i);
        }
        return positions;
    }

    @Transactional(readOnly = true)
    public int estimateForNew(long serviceId) {
        ServiceOffering service = services.findWithOrg(serviceId).orElseThrow(() -> Errors.notFound("Service not found"));
        LocalDate date = settingsService.businessDate(service.getOrganization());
        PlannedQueue base = plan(service, date, false);
        int ahead = indexOf(planWithNewcomer(service, date), Long.MAX_VALUE);
        return WaitTimeEstimator.estimateWaitSeconds(Math.max(ahead, 0), base.averageSeconds(), base.activeCounters());
    }

    @Transactional
    public void refreshAverage(ServiceOffering service) {
        List<Integer> durations = durations(service.getId());
        if (durations.size() >= WaitTimeEstimator.MIN_SAMPLES) {
            service.setAvgServiceSeconds(WaitTimeEstimator.averageSeconds(durations, service.getAvgServiceSeconds()));
        }
    }

    public int effectiveAverage(ServiceOffering service) {
        return WaitTimeEstimator.averageSeconds(durations(service.getId()), service.getAvgServiceSeconds());
    }

    private Views.Token toView(QueueToken token, boolean showPhone) {
        int peopleAhead = 0;
        int wait = 0;
        List<String> serving = List.of();
        if (token.getStatus() == TokenStatus.WAITING) {
            boolean holdPlace = token.getSteppedOutAt() != null;
            PlannedQueue planned = plan(token.getService(), token.getServiceDate(), holdPlace);
            int index = indexOf(planned.order(), token.getId());
            peopleAhead = Math.max(index, 0);
            wait = WaitTimeEstimator.estimateWaitSeconds(peopleAhead, planned.averageSeconds(), planned.activeCounters());
            serving = planned.nowServing();
        } else if (token.getStatus().isActive()) {
            serving = nowServing(token.getService(), token.getServiceDate());
        }
        OrgSettings settings = settingsService.getOrDefault(token.getOrganization().getId());
        Instant grace = token.getSteppedOutAt() == null
                ? null
                : token.getSteppedOutAt().plusSeconds(settings.getGracePeriodSeconds());
        return new Views.Token(
                token.getId(),
                token.getOrganization().getId(),
                token.getService().getId(),
                token.getService().getName(),
                token.getCounter() == null ? null : token.getCounter().getId(),
                token.getCounter() == null ? null : token.getCounter().getName(),
                token.getCustomerName(),
                showPhone ? token.getCustomerPhone() : null,
                token.getDisplayCode(),
                token.getTokenNumber(),
                token.getPriorityLevel().name(),
                token.getType().name(),
                token.getStatus().name(),
                token.getMissedCalls(),
                peopleAhead,
                wait,
                serving,
                token.getCreatedAt(),
                token.getCalledAt(),
                token.getStartedAt(),
                token.getCompletedAt(),
                token.getSteppedOutAt() != null,
                grace,
                token.getNotifyChannel().name()
        );
    }

    private Views.Counter toCounter(Counter counter) {
        QueueToken current = currentToken(counter.getId());
        List<ServiceOffering> handled = counter.getServices().stream()
                .sorted(Comparator.comparing(ServiceOffering::getName))
                .toList();
        List<Views.Token> upNext = preview(counter, handled);
        LocalDate date = settingsService.businessDate(counter.getOrganization());
        int waiting = 0;
        for (ServiceOffering service : handled) {
            waiting += tokens.findByServiceAndDateAndStatus(service.getId(), date, TokenStatus.WAITING).size();
        }
        int avgService = 0;
        int avgWait = 0;
        if (!handled.isEmpty()) {
            int serviceSum = 0;
            int waitSum = 0;
            for (ServiceOffering service : handled) {
                serviceSum += effectiveAverage(service);
                waitSum += estimateForNew(service.getId());
            }
            avgService = serviceSum / handled.size();
            avgWait = waitSum / handled.size();
        }
        return new Views.Counter(
                counter.getId(),
                counter.getOrganization().getId(),
                counter.getName(),
                counter.getStatus().name(),
                counter.getStaffUser() == null ? null : counter.getStaffUser().getId(),
                counter.getStaffUser() == null ? null : counter.getStaffUser().getName(),
                handled.stream().map(ServiceOffering::getId).toList(),
                current == null ? null : toView(current, true),
                upNext,
                waiting,
                avgService,
                avgWait
        );
    }

    private List<Views.Token> preview(Counter counter, List<ServiceOffering> handled) {
        OrgSettings settings = settingsService.getOrDefault(counter.getOrganization().getId());
        LocalDate date = settingsService.businessDate(counter.getOrganization());
        List<MutablePool> pools = new ArrayList<>();
        Map<Long, QueueToken> byId = new HashMap<>();
        for (ServiceOffering service : handled) {
            List<QueueToken> waiting = tokens.findByServiceAndDateAndStatus(service.getId(), date, TokenStatus.WAITING)
                    .stream()
                    .filter(token -> token.getSteppedOutAt() == null)
                    .toList();
            List<QueueSimulator.Candidate> candidates = new ArrayList<>();
            for (QueueToken token : waiting) {
                byId.put(token.getId(), token);
                candidates.add(candidate(token));
            }
            MutablePool pool = new MutablePool();
            pool.serviceId = service.getId();
            pool.ratio = redis.ratio(counter.getOrganization().getId(), service.getId(), date);
            pool.candidates = candidates;
            pools.add(pool);
        }
        List<Views.Token> next = new ArrayList<>();
        for (int n = 0; n < 8; n++) {
            List<QueueSimulator.ServicePool> view = pools.stream()
                    .map(pool -> new QueueSimulator.ServicePool(pool.serviceId, pool.ratio, pool.candidates))
                    .toList();
            QueueSimulator.Candidate chosen = QueueSimulator.pickNext(view, settings.getPriorityRatio(), Instant.now());
            if (chosen == null) {
                break;
            }
            MutablePool owner = pools.stream().filter(pool -> pool.serviceId == chosen.serviceId()).findFirst().orElse(null);
            if (owner == null) {
                break;
            }
            owner.candidates.removeIf(candidate -> candidate.id() == chosen.id());
            if (chosen.band() == QueueSimulator.Band.NORMAL) {
                owner.ratio++;
            } else if (chosen.band() == QueueSimulator.Band.PRIORITY) {
                owner.ratio = 0;
            }
            QueueToken token = byId.get(chosen.id());
            if (token != null) {
                next.add(toView(token, true));
            }
        }
        return next;
    }

    private QueueToken currentToken(long counterId) {
        List<QueueToken> active = tokens.findActiveAtCounter(counterId, List.of(TokenStatus.SERVING, TokenStatus.CALLED));
        return active.stream()
                .min(Comparator.comparing((QueueToken token) -> token.getStatus() == TokenStatus.SERVING ? 0 : 1)
                        .thenComparing(QueueToken::getCalledAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .orElse(null);
    }

    private List<QueueSimulator.Planned> planWithNewcomer(ServiceOffering service, LocalDate date) {
        PlannedQueue planned = plan(service, date, false);
        List<QueueSimulator.Candidate> candidates = new ArrayList<>(planned.waiting().stream().map(this::candidate).toList());
        candidates.add(new QueueSimulator.Candidate(
                Long.MAX_VALUE,
                service.getId(),
                QueueSimulator.Band.NORMAL,
                Instant.now(),
                null
        ));
        return QueueSimulator.plan(
                candidates,
                Math.max(1, planned.activeCounters()),
                planned.averageSeconds(),
                planned.priorityRatio(),
                planned.ratio(),
                Instant.now()
        );
    }

    private PlannedQueue plan(ServiceOffering service, LocalDate date, boolean includeSteppedOut) {
        List<QueueToken> waiting = tokens.findByServiceAndDateAndStatus(service.getId(), date, TokenStatus.WAITING);
        if (!includeSteppedOut) {
            waiting = waiting.stream().filter(token -> token.getSteppedOutAt() == null).toList();
        }
        OrgSettings settings = settingsService.getOrDefault(service.getOrganization().getId());
        int active = (int) counters.countByServiceAndStatus(service.getId(), CounterStatus.ACTIVE);
        int average = effectiveAverage(service);
        int ratio = redis.ratio(service.getOrganization().getId(), service.getId(), date);
        List<QueueSimulator.Planned> order = QueueSimulator.plan(
                waiting.stream().map(this::candidate).toList(),
                Math.max(1, active),
                average,
                settings.getPriorityRatio(),
                ratio,
                Instant.now()
        );
        return new PlannedQueue(waiting, order, active, average, ratio, settings.getPriorityRatio(), nowServing(service, date));
    }

    private List<String> nowServing(ServiceOffering service, LocalDate date) {
        List<String> codes = new ArrayList<>();
        for (TokenStatus status : List.of(TokenStatus.SERVING, TokenStatus.CALLED)) {
            for (QueueToken token : tokens.findByServiceAndDateAndStatus(service.getId(), date, status)) {
                codes.add(token.getDisplayCode());
            }
        }
        return codes;
    }

    private List<Integer> durations(long serviceId) {
        List<Integer> durations = new ArrayList<>();
        for (QueueToken token : tokens.recentCompleted(serviceId, PageRequest.of(0, WaitTimeEstimator.MAX_SAMPLES))) {
            if (token.getStartedAt() != null && token.getCompletedAt() != null) {
                durations.add((int) Duration.between(token.getStartedAt(), token.getCompletedAt()).getSeconds());
            }
        }
        return durations;
    }

    private QueueSimulator.Candidate candidate(QueueToken token) {
        return new QueueSimulator.Candidate(
                token.getId(),
                token.getService().getId(),
                QueueSimulator.bandOf(token.getType(), token.getPriorityLevel()),
                token.getCreatedAt(),
                token.getSlotStart()
        );
    }

    private static int indexOf(List<QueueSimulator.Planned> order, long id) {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).id() == id) {
                return i;
            }
        }
        return -1;
    }

    private static Map<Long, QueueToken> index(List<QueueToken> waiting) {
        Map<Long, QueueToken> byId = new HashMap<>();
        for (QueueToken token : waiting) {
            byId.put(token.getId(), token);
        }
        return byId;
    }

    private void assertCanView(QueueToken token, UserPrincipal viewer) {
        if (viewer == null) {
            throw Errors.forbidden("You cannot view this token");
        }
        if (viewer.isStaffOrAdmin()) {
            if (viewer.getOrgId() != null && !viewer.getOrgId().equals(token.getOrganization().getId())) {
                throw Errors.forbidden("You cannot view a token from another organization");
            }
            return;
        }
        if (!owns(token, viewer)) {
            throw Errors.forbidden("You cannot view this token");
        }
    }

    private boolean owns(QueueToken token, UserPrincipal viewer) {
        if (viewer.getId() != null && token.getCustomer() != null && viewer.getId().equals(token.getCustomer().getId())) {
            return true;
        }
        return viewer.getPhone() != null && viewer.getPhone().equals(token.getCustomerPhone());
    }

    private record PlannedQueue(
            List<QueueToken> waiting,
            List<QueueSimulator.Planned> order,
            int activeCounters,
            int averageSeconds,
            int ratio,
            int priorityRatio,
            List<String> nowServing
    ) {}

    private static final class MutablePool {
        private long serviceId;
        private int ratio;
        private List<QueueSimulator.Candidate> candidates;
    }
}
