package com.queueease.repo;

import com.queueease.domain.Appointment;
import com.queueease.domain.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByOrganizationIdOrderBySlotStartAsc(Long orgId);

    List<Appointment> findByStatusAndSlotStartLessThanEqual(AppointmentStatus status, Instant slotStart);

    List<Appointment> findByCustomerPhoneOrderBySlotStartDesc(String phone);
}
