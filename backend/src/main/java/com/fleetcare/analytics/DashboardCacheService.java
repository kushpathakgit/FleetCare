package com.fleetcare.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis-backed cache for organization-scoped dashboard metrics.
 * Fails open: if Redis is unavailable, callers transparently fall back to PostgreSQL.
 */
@Service
public class DashboardCacheService {

    private static final Logger log = LoggerFactory.getLogger(DashboardCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final Counter hitCounter;
    private final Counter missCounter;
    private final Counter errorCounter;

    public DashboardCacheService(StringRedisTemplate redisTemplate,
                                 ObjectMapper objectMapper,
                                 MeterRegistry meterRegistry,
                                 @Value("${fleetcare.redis.dashboard-cache-ttl-seconds:60}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(ttlSeconds);
        this.hitCounter = Counter.builder("fleetcare.cache.dashboard").tag("result", "hit").register(meterRegistry);
        this.missCounter = Counter.builder("fleetcare.cache.dashboard").tag("result", "miss").register(meterRegistry);
        this.errorCounter = Counter.builder("fleetcare.cache.dashboard").tag("result", "error").register(meterRegistry);
    }

    public String keyFor(UUID organizationId) {
        return "fleetcare:dashboard:" + organizationId + ":monthly";
    }

    public <T> Optional<T> get(UUID organizationId, Class<T> type) {
        try {
            String raw = redisTemplate.opsForValue().get(keyFor(organizationId));
            if (raw == null) {
                missCounter.increment();
                return Optional.empty();
            }
            hitCounter.increment();
            return Optional.of(objectMapper.readValue(raw, type));
        } catch (Exception ex) {
            errorCounter.increment();
            log.warn("Redis dashboard cache GET failed for org {} (falling back to PostgreSQL): {}",
                    organizationId, ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(UUID organizationId, Object value) {
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(keyFor(organizationId), json, ttl);
        } catch (Exception ex) {
            errorCounter.increment();
            log.warn("Redis dashboard cache PUT failed for org {}: {}", organizationId, ex.getMessage());
        }
    }

    public void evict(UUID organizationId) {
        try {
            redisTemplate.delete(keyFor(organizationId));
        } catch (Exception ex) {
            errorCounter.increment();
            log.warn("Redis dashboard cache EVICT failed for org {}: {}", organizationId, ex.getMessage());
        }
    }
}
