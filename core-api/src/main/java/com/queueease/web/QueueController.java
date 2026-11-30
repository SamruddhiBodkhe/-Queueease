package com.queueease.web;

import com.queueease.domain.CounterStatus;
import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.security.SecurityUtils;
import com.queueease.security.UserPrincipal;
import com.queueease.service.OrgAdminService;
import com.queueease.service.QueueQueryService;
import com.queueease.service.StaffDesk;
import com.queueease.service.TokenFlowService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Queue")
public class QueueController {

    private final TokenFlowService tokens;
    private final StaffDesk desk;
    private final QueueQueryService queue;
    private final OrgAdminService admin;

    public QueueController(
            TokenFlowService tokens,
            StaffDesk desk,
            QueueQueryService queue,
            OrgAdminService admin
    ) {
        this.tokens = tokens;
        this.desk = desk;
        this.queue = queue;
        this.admin = admin;
    }

    @PostMapping("/tokens")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Token create(@Valid @RequestBody Requests.CreateToken request) {
        return tokens.create(request, SecurityUtils.current());
    }

    @GetMapping("/tokens/{id}")
    public Views.Token get(@PathVariable long id) {
        return queue.view(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/cancel")
    public Views.Token cancel(@PathVariable long id) {
        return tokens.cancel(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/step-out")
    public Views.Token stepOut(@PathVariable long id) {
        return tokens.stepOut(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/rejoin")
    public Views.Token rejoin(@PathVariable long id) {
        return tokens.rejoin(id, SecurityUtils.current());
    }

    @GetMapping("/services/{id}/queue")
    public Views.QueueSnapshot queue(@PathVariable long id) {
        UserPrincipal principal = SecurityUtils.optional();
        boolean names = principal != null && principal.isStaffOrAdmin();
        return queue.snapshot(id, names);
    }

    @GetMapping("/display/{orgId}")
    public Views.Display display(@PathVariable long orgId) {
        return queue.display(orgId);
    }

    @GetMapping("/counters")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public List<Views.Counter> counters(@RequestParam long orgId) {
        UserPrincipal principal = SecurityUtils.current();
        if (principal.getOrgId() != null && !principal.getOrgId().equals(orgId)) {
            throw com.queueease.service.Errors.forbidden("You cannot view counters for another organization");
        }
        return queue.counterBoard(orgId);
    }

    @GetMapping("/public/organizations")
    public List<Views.Organization> publicOrganizations() {
        return admin.listOrganizations();
    }

    @GetMapping("/public/organizations/{id}")
    public Views.Organization publicOrganization(@PathVariable long id) {
        return admin.organization(id);
    }

    @GetMapping("/public/organizations/{id}/services")
    public List<Views.Service> publicServices(@PathVariable long id) {
        return admin.listServices(id, true);
    }

    @PostMapping("/counters/{id}/call-next")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token callNext(@PathVariable long id) {
        return desk.callNext(id, SecurityUtils.current());
    }

    @PostMapping("/counters/{id}/pause")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Counter pause(@PathVariable long id) {
        return tokens.setCounterStatus(id, CounterStatus.PAUSED, SecurityUtils.current());
    }

    @PostMapping("/counters/{id}/resume")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Counter resume(@PathVariable long id) {
        return tokens.setCounterStatus(id, CounterStatus.ACTIVE, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/serve")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token serve(@PathVariable long id) {
        return tokens.serve(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/complete")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token complete(@PathVariable long id) {
        return tokens.complete(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/no-show")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token noShow(@PathVariable long id) {
        return tokens.noShow(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/recall")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token recall(@PathVariable long id) {
        return tokens.recall(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/skip")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token skip(@PathVariable long id) {
        return tokens.skip(id, SecurityUtils.current());
    }

    @PostMapping("/tokens/{id}/transfer")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Views.Token transfer(@PathVariable long id, @Valid @RequestBody Requests.Transfer request) {
        return tokens.transfer(id, request, SecurityUtils.current());
    }
}
