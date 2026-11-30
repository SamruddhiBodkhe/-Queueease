package com.queueease.security;

import com.queueease.config.AppProperties;
import com.queueease.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class JwtService {

    private final SecretKey key;
    private final AppProperties properties;

    public JwtService(AppProperties properties) {
        this.properties = properties;
        byte[] bytes = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    public String accessToken(UserPrincipal principal, boolean guest) {
        Instant now = Instant.now();
        int minutes = guest ? properties.jwt().guestMinutes() : properties.jwt().accessMinutes();
        Instant exp = now.plusSeconds(minutes * 60L);
        Map<String, Object> claims = new HashMap<>();
        if (principal.getId() != null) {
            claims.put("uid", principal.getId());
        }
        if (principal.getOrgId() != null) {
            claims.put("orgId", principal.getOrgId());
        }
        claims.put("role", principal.getRole().name());
        claims.put("name", principal.getName());
        if (principal.getPhone() != null) {
            claims.put("phone", principal.getPhone());
        }
        if (principal.getEmail() != null) {
            claims.put("email", principal.getEmail());
        }
        String subject = principal.getId() != null
                ? String.valueOf(principal.getId())
                : principal.getPhone();
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key)
                .compact();
    }

    public UserPrincipal parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        Long uid = numberClaim(claims, "uid");
        Long orgId = numberClaim(claims, "orgId");
        Role role = Role.valueOf(claims.get("role", String.class));
        return new UserPrincipal(
                uid,
                orgId,
                claims.get("email", String.class),
                claims.get("phone", String.class),
                claims.get("name", String.class),
                role
        );
    }

    private Long numberClaim(Claims claims, String name) {
        Object value = claims.get(name);
        if (value == null) {
            return null;
        }
        return Long.valueOf(value.toString());
    }
}
