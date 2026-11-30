package com.queueease.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueease.config.AppProperties;
import com.queueease.domain.QueueToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
public class NotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationPublisher.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final String workerWakeUrl;
    private final HttpClient wakeClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public NotificationPublisher(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            AppProperties properties,
            @Value("${WORKER_WAKE_URL:}") String workerWakeUrl,
            @Value("${WORKER_HOST:}") String workerHost,
            @Value("${WORKER_PORT:}") String workerPort
    ) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.properties = properties;
        if (!workerHost.isBlank() && !workerPort.isBlank()) {
            this.workerWakeUrl = "http://" + workerHost + ":" + workerPort + "/health";
        } else {
            this.workerWakeUrl = workerWakeUrl;
        }
    }

    public void send(QueueToken token, String type, Integer peopleAhead) {
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("tokenId", token.getId());
        job.put("orgId", token.getOrganization().getId());
        job.put("serviceId", token.getService().getId());
        job.put("channel", token.getNotifyChannel().name());
        job.put("type", type);
        job.put("phone", token.getCustomerPhone());
        job.put("email", token.getCustomerEmail());
        job.put("displayCode", token.getDisplayCode());
        job.put("serviceName", token.getService().getName());
        job.put("counterName", token.getCounter() == null ? null : token.getCounter().getName());
        job.put("peopleAhead", peopleAhead);
        push(job, "token " + token.getId());
    }

    public void sendBooking(String to, String customerName, String orgName, String serviceName, String when) {
        if (to == null || to.isBlank()) {
            return;
        }
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("channel", "EMAIL");
        job.put("type", "APPOINTMENT_BOOKED");
        job.put("email", to.trim());
        job.put("displayCode", "Appointment");
        job.put("serviceName", serviceName);
        job.put("message", customerName + " booked " + serviceName + " at " + orgName + " for " + when + ".");
        push(job, to);
    }

    private void push(Map<String, Object> job, String label) {
        try {
            redis.opsForList().rightPush(properties.notifications().inboxKey(), objectMapper.writeValueAsString(job));
            wakeWorker();
        } catch (JsonProcessingException ex) {
            log.error("failed to encode notification for {}", label, ex);
        } catch (RuntimeException ex) {
            log.error("failed to enqueue notification for {}", label, ex);
        }
    }

    private void wakeWorker() {
        if (workerWakeUrl == null || workerWakeUrl.isBlank()) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(workerWakeUrl))
                .timeout(Duration.ofSeconds(90))
                .GET()
                .build();
        CompletableFuture.runAsync(() -> {
            try {
                wakeClient.send(request, HttpResponse.BodyHandlers.discarding());
            } catch (Exception ex) {
                log.warn("email worker did not wake: {}", ex.toString());
            }
        });
    }
}
