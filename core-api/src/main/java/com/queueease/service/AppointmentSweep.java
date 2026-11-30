package com.queueease.service;

import com.queueease.domain.AppointmentStatus;
import com.queueease.repo.AppointmentRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class AppointmentSweep {

    private final AppointmentRepository appointments;
    private final AppointmentService appointmentService;

    public AppointmentSweep(AppointmentRepository appointments, AppointmentService appointmentService) {
        this.appointments = appointments;
        this.appointmentService = appointmentService;
    }

    public void mergeDue() {
        appointments.findByStatusAndSlotStartLessThanEqual(AppointmentStatus.BOOKED, Instant.now())
                .forEach(appointment -> appointmentService.mergeOne(appointment.getId()));
    }
}
