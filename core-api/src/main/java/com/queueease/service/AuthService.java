package com.queueease.service;

import com.queueease.config.AppProperties;
import com.queueease.domain.Organization;
import com.queueease.domain.RefreshToken;
import com.queueease.domain.Role;
import com.queueease.domain.UserAccount;
import com.queueease.dto.Requests;
import com.queueease.dto.Views;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.RefreshTokenRepository;
import com.queueease.repo.UserAccountRepository;
import com.queueease.security.JwtService;
import com.queueease.security.UserPrincipal;
import com.queueease.web.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final OrganizationRepository organizations;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AuthService(
            UserAccountRepository users,
            OrganizationRepository organizations,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AppProperties properties
    ) {
        this.users = users;
        this.organizations = organizations;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
    }

    @Transactional
    public Views.Auth register(Requests.Register request) {
        if (users.findByEmailIgnoreCase(request.email().trim()).isPresent()) {
            throw Errors.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        UserAccount user = new UserAccount();
        user.setName(request.name().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPhone(request.phone() == null ? null : Phones.normalize(request.phone()));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.CUSTOMER);
        if (request.orgId() != null) {
            user.setOrganization(organizations.findById(request.orgId())
                    .orElseThrow(() -> Errors.notFound("Organization not found")));
        }
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw Errors.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        return issue(user, false);
    }

    @Transactional
    public Views.Auth login(Requests.Login request) {
        UserAccount user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.of(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Email or password is incorrect"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.of(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Email or password is incorrect");
        }
        if (user.getOrganization() != null) {
            user.getOrganization().getId();
        }
        return issue(user, false);
    }

    @Transactional
    public Views.Auth refresh(Requests.Refresh request) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(request.refreshToken()))
                .orElseThrow(() -> ApiException.of(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Refresh token is invalid"));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.of(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Refresh token is invalid");
        }
        stored.setRevoked(true);
        UserAccount user = stored.getUser();
        if (user.getOrganization() != null) {
            user.getOrganization().getId();
        }
        return issue(user, false);
    }

    @Transactional
    public void logout(Requests.Refresh request) {
        refreshTokens.findByTokenHash(hash(request.refreshToken())).ifPresent(token -> token.setRevoked(true));
    }

    public Views.Auth guest(Requests.Guest request) {
        if (request.orgId() != null) {
            organizations.findById(request.orgId()).orElseThrow(() -> Errors.notFound("Organization not found"));
        }
        String phone = Phones.normalize(request.phone());
        UserPrincipal principal = new UserPrincipal(
                null,
                request.orgId(),
                null,
                phone,
                request.name().trim(),
                Role.GUEST
        );
        String access = jwtService.accessToken(principal, true);
        return new Views.Auth(
                access,
                null,
                "Bearer",
                properties.jwt().guestMinutes() * 60L,
                new Views.Profile(null, request.orgId(), request.name().trim(), null, phone, Role.GUEST.name())
        );
    }

    public Views.Profile profile(UserPrincipal principal) {
        return new Views.Profile(
                principal.getId(),
                principal.getOrgId(),
                principal.getName(),
                principal.getEmail(),
                principal.getPhone(),
                principal.getRole().name()
        );
    }

    private Views.Auth issue(UserAccount user, boolean guest) {
        Long orgId = user.getOrganization() == null ? null : user.getOrganization().getId();
        UserPrincipal principal = new UserPrincipal(
                user.getId(),
                orgId,
                user.getEmail(),
                user.getPhone(),
                user.getName(),
                user.getRole()
        );
        String refresh = newRefreshToken();
        RefreshToken stored = new RefreshToken();
        stored.setUser(user);
        stored.setTokenHash(hash(refresh));
        stored.setExpiresAt(Instant.now().plusSeconds(properties.jwt().refreshDays() * 86400L));
        stored.setRevoked(false);
        refreshTokens.save(stored);
        return new Views.Auth(
                jwtService.accessToken(principal, guest),
                refresh,
                "Bearer",
                properties.jwt().accessMinutes() * 60L,
                profile(principal)
        );
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
