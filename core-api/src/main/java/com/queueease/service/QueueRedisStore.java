package com.queueease.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class QueueRedisStore {

    private static final Duration TTL = Duration.ofHours(48);
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String ENSURE = """
            local current = tonumber(redis.call('GET', KEYS[1]) or '0')
            local minimum = tonumber(ARGV[1])
            if current < minimum then
              redis.call('SET', KEYS[1], ARGV[1])
            end
            redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2]))
            return redis.call('GET', KEYS[1])
            """;

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<String> ensureScript = new DefaultRedisScript<>(ENSURE, String.class);

    public QueueRedisStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public int nextNumber(long orgId, long serviceId, LocalDate date) {
        String key = counterKey(orgId, serviceId, date);
        Long value = redis.opsForValue().increment(key);
        redis.expire(key, TTL);
        return value == null ? 1 : value.intValue();
    }

    public void ensureAtLeast(long orgId, long serviceId, LocalDate date, int minimum) {
        redis.execute(
                ensureScript,
                List.of(counterKey(orgId, serviceId, date)),
                String.valueOf(minimum),
                String.valueOf(TTL.toSeconds())
        );
    }

    public void addWaiting(long orgId, long serviceId, LocalDate date, long tokenId, Instant createdAt) {
        String key = queueKey(orgId, serviceId, date);
        redis.opsForZSet().add(key, String.valueOf(tokenId), createdAt.toEpochMilli());
        redis.expire(key, TTL);
    }

    public void removeWaiting(long orgId, long serviceId, LocalDate date, long tokenId) {
        redis.opsForZSet().remove(queueKey(orgId, serviceId, date), String.valueOf(tokenId));
    }

    public void replaceWaiting(long orgId, long serviceId, LocalDate date, List<long[]> idAndEpochMillis) {
        String key = queueKey(orgId, serviceId, date);
        redis.delete(key);
        for (long[] row : idAndEpochMillis) {
            redis.opsForZSet().add(key, String.valueOf(row[0]), row[1]);
        }
        if (!idAndEpochMillis.isEmpty()) {
            redis.expire(key, TTL);
        }
    }

    public int ratio(long orgId, long serviceId, LocalDate date) {
        String value = redis.opsForValue().get(ratioKey(orgId, serviceId, date));
        if (value == null || value.isBlank()) {
            return 0;
        }
        return Integer.parseInt(value);
    }

    public void noteServed(long orgId, long serviceId, LocalDate date, QueueSimulator.Band band) {
        String key = ratioKey(orgId, serviceId, date);
        if (band == QueueSimulator.Band.NORMAL) {
            redis.opsForValue().increment(key);
        } else if (band == QueueSimulator.Band.PRIORITY) {
            redis.opsForValue().set(key, "0");
        } else {
            return;
        }
        redis.expire(key, TTL);
    }

    public boolean tryLock(String name, Duration ttl) {
        Boolean ok = redis.opsForValue().setIfAbsent("lock:" + name, "1", ttl);
        return Boolean.TRUE.equals(ok);
    }

    public static String counterKey(long orgId, long serviceId, LocalDate date) {
        return "token:" + orgId + ":" + serviceId + ":" + DAY.format(date);
    }

    public static String queueKey(long orgId, long serviceId, LocalDate date) {
        return "queue:" + orgId + ":" + serviceId + ":" + DAY.format(date);
    }

    private static String ratioKey(long orgId, long serviceId, LocalDate date) {
        return "ratio:" + orgId + ":" + serviceId + ":" + DAY.format(date);
    }
}
