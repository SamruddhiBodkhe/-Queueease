package com.queueease.web;

import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.security.SecurityUtils;
import com.queueease.service.AuthService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.Auth register(@Valid @RequestBody Requests.Register request) {
        return auth.register(request);
    }

    @PostMapping("/login")
    public Views.Auth login(@Valid @RequestBody Requests.Login request) {
        return auth.login(request);
    }

    @PostMapping("/refresh")
    public Views.Auth refresh(@Valid @RequestBody Requests.Refresh request) {
        return auth.refresh(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody Requests.Refresh request) {
        auth.logout(request);
    }

    @PostMapping("/guest")
    public Views.Auth guest(@Valid @RequestBody Requests.Guest request) {
        return auth.guest(request);
    }

    @GetMapping("/me")
    public Views.Profile me() {
        return auth.profile(SecurityUtils.current());
    }
}
