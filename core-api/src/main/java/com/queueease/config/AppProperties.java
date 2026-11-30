package com.queueease.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        RateLimit rateLimit,
        Scheduling scheduling,
        Notifications notifications,
        String instanceId
) {
    public record Jwt(String secret, int accessMinutes, int refreshDays, int guestMinutes) {}

    public record Cors(String origins) {
        public List<String> originList() {
            return Arrays.stream(origins.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .toList();
        }
    }

    public record RateLimit(int requestsPerMinute) {}

    public record Scheduling(boolean enabled) {}

    public record Notifications(String inboxKey) {}
}
