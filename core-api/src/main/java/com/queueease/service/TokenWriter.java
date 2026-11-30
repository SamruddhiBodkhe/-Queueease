package com.queueease.service;

import com.queueease.domain.NotifyChannel;
import com.queueease.domain.PriorityLevel;
import com.queueease.domain.QueueToken;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.TokenStatus;
import com.queueease.domain.TokenType;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.repo.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
public class TokenWriter {

    private static final List<TokenStatus> OCCUPYING = List.of(TokenStatus.WAITING, TokenStatus.CALLED, TokenStatus.SERVING);

    private final ServiceOfferingRepository services;
    private final QueueTokenRepository tokens;
    private final UserAccountRepository users;
    private final TokenEffects effects;

    public TokenWriter(
            ServiceOfferingRepository services,
            QueueTokenRepository tokens,
            UserAccountRepository users,
            TokenEffects effects
    ) {
        this.services = services;
        this.tokens = tokens;
        this.users = users;
        this.effects = effects;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long insert(NewToken command) {
        ServiceOffering service = services.lockById(command.serviceId())
                .orElseThrow(() -> Errors.notFound("Service not found"));
        long active = tokens.countInQueue(service.getId(), command.serviceDate(), OCCUPYING);
        if (active >= service.getMaxQueueSize()) {
            throw Errors.conflict("QUEUE_FULL", "This queue is full. Please try again later.");
        }
        if (tokens.countActive(command.phone(), service.getId(), command.serviceDate(), OCCUPYING) > 0) {
            throw Errors.conflict(
                    "DUPLICATE_ACTIVE_TOKEN",
                    "This phone already has an active token for " + service.getName() + "."
            );
        }
        QueueToken token = new QueueToken();
        token.setOrganization(service.getOrganization());
        token.setService(service);
        if (command.customerId() != null) {
            token.setCustomer(users.getReferenceById(command.customerId()));
        }
        token.setCustomerName(command.name());
        token.setCustomerPhone(command.phone());
        token.setCustomerEmail(command.email());
        token.setTokenNumber(command.number());
        token.setDisplayCode(TokenCodes.format(service.getCodePrefix(), command.number()));
        token.setPriorityLevel(command.priority());
        token.setType(command.type());
        token.setStatus(TokenStatus.WAITING);
        token.setMissedCalls(0);
        token.setCreatedAt(Instant.now());
        token.setServiceDate(command.serviceDate());
        token.setAlertSent(false);
        token.setNotifyChannel(command.channel());
        token.setSlotStart(command.slotStart());
        token.setAppointmentId(command.appointmentId());
        tokens.saveAndFlush(token);
        long id = token.getId();
        if (command.announce()) {
            AfterCommit.run(() -> effects.created(id));
        }
        return id;
    }

    public record NewToken(
            long orgId,
            long serviceId,
            Long customerId,
            String name,
            String phone,
            String email,
            int number,
            PriorityLevel priority,
            TokenType type,
            NotifyChannel channel,
            LocalDate serviceDate,
            Instant slotStart,
            Long appointmentId,
            boolean announce
    ) {}
}
