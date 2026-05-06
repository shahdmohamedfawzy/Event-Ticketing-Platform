package com.team23.eventticketing.user.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

@Component
public class CacheUtils {

    private static final Logger log = LoggerFactory.getLogger(CacheUtils.class);

    private final RedisTemplate<String, Object> redisTemplate;

    public CacheUtils(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // Save a value with TTL in seconds
    public void put(String key, Object value, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(key, value.toString(), ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Redis put failed for key {}: {}", key, e.getMessage());
        }
    }

    // Get a value
    public Object get(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Redis get failed for key {}: {}", key, e.getMessage());
            return null;
        }
    }

    // Delete a single exact key
    public void evict(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Redis evict failed for key {}: {}", key, e.getMessage());
        }
    }

    // Delete all keys matching a pattern e.g. "user-service::S1-F3::*"
    public void evictByPattern(String pattern) {
        try {
            Set<String> keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.debug("Evicted {} keys matching pattern {}", keys.size(), pattern);
            }
        } catch (Exception e) {
            // soft dependency — Redis being down must not break the app
            log.warn("Redis evictByPattern failed for pattern {}: {}", pattern, e.getMessage());
        }
    }

    // Check if a key exists
    public boolean exists(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            log.warn("Redis exists check failed for key {}: {}", key, e.getMessage());
            return false;
        }
    }
}
