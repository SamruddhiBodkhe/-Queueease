package com.queueease.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class EventPublisher {

    public static final String CHANNEL = "queue.events";

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public EventPublisher(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public void publish(
            String event,
            Long orgId,
            Long serviceId,
            Long tokenId,
            Long counterId,
            String displayCode,
            String message
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", event);
        body.put("orgId", orgId);
        body.put("serviceId", serviceId);
        body.put("tokenId", tokenId);
        body.put("counterId", counterId);
        body.put("displayCode", displayCode);
        body.put("message", message);
        body.put("occurredAt", Instant.now().toString());
        try {
            redis.convertAndSend(CHANNEL, objectMapper.writeValueAsString(body));
        } catch (JsonProcessingException ex) {
            log.error("failed to encode queue event {}", event, ex);
        } catch (RuntimeException ex) {
            log.error("failed to publish queue event {}", event, ex);
        }
    }
}
