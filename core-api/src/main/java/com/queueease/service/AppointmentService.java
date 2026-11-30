package com.queueease.service;

import com.queueease.domain.Appointment;
import com.queueease.domain.AppointmentStatus;
import com.queueease.domain.Organization;
import com.queueease.domain.QueueToken;
import com.queueease.domain.ServiceOffering;
import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.repo.AppointmentRepository;
import com.queueease.repo.QueueTokenRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.repo.UserAccountRepository;
import com.queueease.security.UserPrincipal;
import com.queueease.web.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);

    private final AppointmentRepository appointments;
    private final ServiceOfferingRepository services;
    private final QueueTokenRepository tokens;
    private final UserAccountRepository users;
    private final TokenFlowService tokenFlow;
    private final NotificationPublisher notifications;

    public AppointmentService(
            AppointmentRepository appointments,
            ServiceOfferingRepository services,
            QueueTokenRepository tokens,
            UserAccountRepository users,
            TokenFlowService tokenFlow,
            NotificationPublisher notifications
    ) {
        this.appointments = appointments;
        this.services = services;
        this.tokens = tokens;
        this.users = users;
        this.tokenFlow = tokenFlow;
        this.notifications = notifications;
    }

    @Transactional
    public Views.Appointment book(Requests.Appointment request, UserPrincipal principal) {
        ServiceOffering service = services.findWithOrg(request.serviceId())
                .orElseThrow(() -> Errors.notFound("Service not found"));
        if (!service.getOrganization().getId().equals(request.orgId())) {
            throw Errors.badRequest("VALIDATION_ERROR", "Service does not belong to this organization");
        }
        if (!service.isActive()) {
            throw Errors.conflict("SERVICE_INACTIVE", "This service is not accepting appointments");
        }
        if (principal.isStaffOrAdmin() && principal.getOrgId() != null && !principal.getOrgId().equals(request.orgId())) {
            throw Errors.forbidden("You can only book appointments for your organization");
        }
        Organization org = service.getOrganization();
        Instant slot = request.slotStart();
        if (!slot.isAfter(Instant.now().plusSeconds(60)) || slot.isAfter(Instant.now().plus(Duration.ofDays(30)))) {
            throw Errors.badRequest("APPOINTMENT_SLOT_INVALID", "Choose a slot between 1 minute and 30 days from now");
        }
        ZonedDateTime local = slot.atZone(ZoneId.of(org.getTimezone()));
        OrgCalendar.ClosedReason reason = OrgCalendar.check(
                org.isQueueOpen(),
                org.getOpenTime(),
                org.getCloseTime(),
                org.getWorkingDays(),
                local.toLocalTime(),
                local.getDayOfWeek()
        );
        if (reason != OrgCalendar.ClosedReason.NONE) {
            throw Errors.badRequest("APPOINTMENT_SLOT_INVALID", "That slot is outside working hours");
        }
        String name;
        String phone;
        String email = blank(request.customerEmail());
        Long customerId = null;
        if (principal.isStaffOrAdmin()) {
            if (request.customerName() == null || request.customerName().isBlank()
                    || request.customerPhone() == null || request.customerPhone().isBlank()) {
                throw Errors.badRequest("VALIDATION_ERROR", "Customer name and phone are required");
            }
            name = request.customerName().trim();
            phone = Phones.normalize(request.customerPhone());
        } else {
            phone = principal.getPhone() == null ? Phones.normalize(request.customerPhone()) : principal.getPhone();
            if (phone == null || phone.isBlank()) {
                throw Errors.badRequest("VALIDATION_ERROR", "A phone number is required");
            }
            name = request.customerName() == null || request.customerName().isBlank()
                    ? principal.getName()
                    : request.customerName().trim();
            if (email == null) {
                email = principal.getEmail();
            }
            if (principal.getRole().name().equals("CUSTOMER")) {
                customerId = principal.getId();
            }
        }
        Appointment appointment = new Appointment();
        appointment.setOrganization(org);
        appointment.setService(service);
        if (customerId != null) {
            appointment.setCustomer(users.getReferenceById(customerId));
        }
        appointment.setCustomerName(name);
        appointment.setCustomerPhone(phone);
        appointment.setCustomerEmail(email);
        appointment.setSlotStart(slot);
        if (email == null || email.isBlank()) {
            throw Errors.badRequest("VALIDATION_ERROR", "An email address is required so we can send the booking confirmation");
        }
        appointment.setStatus(AppointmentStatus.BOOKED);
        appointments.save(appointment);
        String when = slot.atZone(ZoneId.of(org.getTimezone())).format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"));
        notifications.sendBooking(email, name, org.getName(), service.getName(), when);
        return toView(appointment);
    }

    @Transactional(readOnly = true)
    public List<Views.Appointment> list(long orgId, UserPrincipal principal) {
        if (principal.isStaffOrAdmin()) {
            if (principal.getOrgId() != null && !principal.getOrgId().equals(orgId)) {
                throw Errors.forbidden("You cannot view appointments for another organization");
            }
            return appointments.findByOrganizationIdOrderBySlotStartAsc(orgId).stream().map(this::toView).toList();
        }
        if (principal.getPhone() == null) {
            return List.of();
        }
        return appointments.findByCustomerPhoneOrderBySlotStartDesc(principal.getPhone()).stream()
                .filter(appointment -> appointment.getOrganization().getId().equals(orgId))
                .map(this::toView)
                .toList();
    }

    @Transactional
    public void mergeOne(long appointmentId) {
        Appointment appointment = appointments.findById(appointmentId).orElse(null);
        if (appointment == null || appointment.getStatus() != AppointmentStatus.BOOKED) {
            return;
        }
        if (appointment.getSlotStart().isAfter(Instant.now())) {
            return;
        }
        try {
            long tokenId = tokenFlow.issueAppointmentToken(
                    appointment.getOrganization().getId(),
                    appointment.getService().getId(),
                    appointment.getCustomer() == null ? null : appointment.getCustomer().getId(),
                    appointment.getCustomerName(),
                    appointment.getCustomerPhone(),
                    appointment.getCustomerEmail(),
                    appointment.getSlotStart(),
                    appointment.getId()
            );
            QueueToken token = tokens.findById(tokenId).orElseThrow();
            appointment.setToken(token);
            appointment.setStatus(AppointmentStatus.MERGED);
        } catch (ApiException ex) {
            log.info("appointment {} not merged yet: {}", appointmentId, ex.getCode());
            if (appointment.getSlotStart().plus(Duration.ofHours(2)).isBefore(Instant.now())) {
                appointment.setStatus(AppointmentStatus.MISSED);
            }
        }
    }

    private Views.Appointment toView(Appointment appointment) {
        return new Views.Appointment(
                appointment.getId(),
                appointment.getOrganization().getId(),
                appointment.getService().getId(),
                appointment.getService().getName(),
                appointment.getCustomerName(),
                appointment.getCustomerPhone(),
                appointment.getSlotStart(),
                appointment.getToken() == null ? null : appointment.getToken().getId(),
                appointment.getStatus().name()
        );
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
