package com.fintech.wallet.lock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisDistributedLockManager {

    private final RedisTemplate<String, String> redisTemplate;

    private static final String RELEASE_SCRIPT =
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
            "  return redis.call('del', KEYS[1]) " +
            "else " +
            "  return 0 " +
            "end";

    public boolean acquireLock(String lockKey, String lockValue, Duration leaseTime) {
        try {
            Boolean success = redisTemplate.opsForValue().setIfAbsent(lockKey, lockValue, leaseTime);
            boolean acquired = success != null && success;
            if (acquired) {
                log.debug("Acquired lock: {} with value: {}", lockKey, lockValue);
            }
            return acquired;
        } catch (Exception e) {
            log.error("Error acquiring Redis lock for key: {}", lockKey, e);
            return false;
        }
    }

    public boolean releaseLock(String lockKey, String lockValue) {
        try {
            DefaultRedisScript<Long> redisScript = new DefaultRedisScript<>(RELEASE_SCRIPT, Long.class);
            Long result = redisTemplate.execute(redisScript, Collections.singletonList(lockKey), lockValue);
            boolean released = result != null && result == 1L;
            if (released) {
                log.debug("Released lock: {} with value: {}", lockKey, lockValue);
            } else {
                log.warn("Failed to release lock: {} (value mismatch or lock already expired)", lockKey);
            }
            return released;
        } catch (Exception e) {
            log.error("Error releasing Redis lock for key: {}", lockKey, e);
            return false;
        }
    }
}
