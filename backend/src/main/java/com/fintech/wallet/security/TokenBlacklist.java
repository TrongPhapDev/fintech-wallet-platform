package com.fintech.wallet.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

@Component
@Slf4j
public class TokenBlacklist {

    private final RedisTemplate<String, String> redisTemplate;

    private final Set<String> inMemoryBlacklist = ConcurrentHashMap.newKeySet();

    private static final String BLACKLIST_PREFIX = "blacklist:jwt:";
    private static final Duration BLACKLIST_TTL = Duration.ofMinutes(15);

    public TokenBlacklist(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void blacklist(String token) {
        try {
            redisTemplate.opsForValue().set(
                    BLACKLIST_PREFIX + token,
                    "revoked",
                    BLACKLIST_TTL
            );
            log.debug("Token blacklisted in Redis");
        } catch (Exception e) {

            inMemoryBlacklist.add(token);
            log.warn("Redis unavailable, token blacklisted in-memory: {}", e.getMessage());
        }
    }

    public boolean isBlacklisted(String token) {

        if (inMemoryBlacklist.contains(token)) {
            return true;
        }

        try {
            Boolean exists = redisTemplate.hasKey(BLACKLIST_PREFIX + token);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Redis unavailable for blacklist check: {}", e.getMessage());
            return false;
        }
    }
}
