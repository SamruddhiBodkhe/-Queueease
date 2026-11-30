package com.queueease.web;

import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.security.SecurityUtils;
import com.queueease.service.AppointmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/appointments")
@Tag(name = "Appointments")
public class AppointmentController {

    private final AppointmentService appointments;

    public AppointmentController(AppointmentService appointments) {
        this.appointments = appointments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Appointment book(@Valid @RequestBody Requests.Appointment request) {
        return appointments.book(request, SecurityUtils.current());
    }

    @GetMapping
    public List<Views.Appointment> list(@RequestParam long orgId) {
        return appointments.list(orgId, SecurityUtils.current());
    }
}
