package com.fleetcare.ai.service;

import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.common.exception.RateLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Redis-backed fixed-window rate limiter for AI endpoints (default: 10 requests/user/minute).
 * Fails open with warning log if Redis is unavailable so users are not locked out of FleetCare.
 */
@Service
public class AiRateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(AiRateLimiterService.class);

    private final StringRedisTemplate redisTemplate;
    private final int maxRequestsPerMinute;

    public AiRateLimiterService(StringRedisTemplate redisTemplate, AiFeatureProperties properties) {
        this.redisTemplate = redisTemplate;
        this.maxRequestsPerMinute = properties.getRateLimitPerMinute();
    }

    public void checkLimit(UUID userId) {
        long epochMinute = Instant.now().getEpochSecond() / 60;
        String key = "fleetcare:ratelimit:ai:" + userId + ":" + epochMinute;
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofSeconds(65));
            }
            if (count != null && count > maxRequestsPerMinute) {
                throw new RateLimitExceededException(
                        "AI request limit exceeded (" + maxRequestsPerMinute + " requests per minute). Please wait and try again."
                );
            }
        } catch (RateLimitExceededException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Redis AI rate limiter unavailable for user {} (failing open): {}", userId, ex.getMessage());
        }
    }
}
