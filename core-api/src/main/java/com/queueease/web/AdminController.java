package com.queueease.web;

import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.security.SecurityUtils;
import com.queueease.service.OrgAdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final OrgAdminService admin;

    public AdminController(OrgAdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/organizations")
    public List<Views.Organization> listOrganizations() {
        return admin.listOrganizations();
    }

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Organization createOrganization(@Valid @RequestBody Requests.Organization request) {
        return admin.createOrganization(request);
    }

    @GetMapping("/organizations/{id}")
    public Views.Organization getOrganization(@PathVariable long id) {
        return admin.organization(id);
    }

    @PutMapping("/organizations/{id}")
    public Views.Organization updateOrganization(@PathVariable long id, @Valid @RequestBody Requests.Organization request) {
        return admin.updateOrganization(id, request);
    }

    @DeleteMapping("/organizations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteOrganization(@PathVariable long id) {
        admin.deleteOrganization(id);
    }

    @GetMapping("/organizations/{id}/settings")
    public Views.Settings getSettings(@PathVariable long id) {
        return admin.getSettings(id);
    }

    @PutMapping("/organizations/{id}/settings")
    public Views.Settings updateSettings(@PathVariable long id, @Valid @RequestBody Requests.Settings request) {
        return admin.updateSettings(id, request);
    }

    @GetMapping("/services")
    public List<Views.Service> listServices(@RequestParam long orgId) {
        return admin.listServices(orgId, false);
    }

    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Service createService(@Valid @RequestBody Requests.Service request) {
        return admin.createService(request);
    }

    @PutMapping("/services/{id}")
    public Views.Service updateService(@PathVariable long id, @Valid @RequestBody Requests.Service request) {
        return admin.updateService(id, request);
    }

    @DeleteMapping("/services/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteService(@PathVariable long id) {
        admin.deleteService(id);
    }

    @PostMapping("/counters")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Counter createCounter(@Valid @RequestBody Requests.Counter request) {
        return admin.createCounter(request);
    }

    @PutMapping("/counters/{id}")
    public Views.Counter updateCounter(@PathVariable long id, @Valid @RequestBody Requests.Counter request) {
        return admin.updateCounter(id, request);
    }

    @DeleteMapping("/counters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCounter(@PathVariable long id) {
        admin.deleteCounter(id);
    }

    @GetMapping("/staff")
    public List<Views.Staff> listStaff(@RequestParam long orgId) {
        return admin.listStaff(orgId);
    }

    @PostMapping("/staff")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Staff createStaff(@Valid @RequestBody Requests.Staff request) {
        return admin.createStaff(request, SecurityUtils.current());
    }

    @DeleteMapping("/staff/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStaff(@PathVariable long id) {
        admin.deleteStaff(id, SecurityUtils.current());
    }
}
