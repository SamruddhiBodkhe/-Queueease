package com.queueease.web;

import com.queueease.dto.Views;
import com.queueease.security.SecurityUtils;
import com.queueease.security.UserPrincipal;
import com.queueease.service.Errors;
import com.queueease.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/summary")
    public Views.Summary summary(
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return reports.summary(resolveOrg(orgId), from, to);
    }

    @GetMapping("/by-service")
    public List<Views.ServiceReport> byService(
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return reports.byService(resolveOrg(orgId), from, to);
    }

    @GetMapping("/by-counter")
    public List<Views.CounterReport> byCounter(
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return reports.byCounter(resolveOrg(orgId), from, to);
    }

    @GetMapping("/peak-hours")
    public List<Views.PeakHour> peakHours(
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return reports.peakHours(resolveOrg(orgId), from, to);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        byte[] body = reports.export(resolveOrg(orgId), from, to, format);
        boolean pdf = "pdf".equalsIgnoreCase(format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=queue-report." + (pdf ? "pdf" : "csv"))
                .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("text/csv"))
                .body(body);
    }

    private long resolveOrg(Long orgId) {
        UserPrincipal principal = SecurityUtils.current();
        if (orgId == null) {
            if (principal.getOrgId() == null) {
                throw Errors.badRequest("VALIDATION_ERROR", "orgId is required");
            }
            return principal.getOrgId();
        }
        if (principal.getOrgId() != null && !principal.getOrgId().equals(orgId)) {
            throw Errors.forbidden("You cannot view reports for another organization");
        }
        return orgId;
    }
}
