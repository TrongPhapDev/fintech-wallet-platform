package com.fintech.wallet.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

/**
 * JWT Token Blacklist — invalidates access tokens on logout.
 *
 * Problem: JWT access tokens are stateless. Even after logout,
 * a leaked access token remains valid until expiration (15 minutes).
 *
 * Solution: Maintain a blacklist of revoked token IDs.
 * On logout, add the current access token to the blacklist.
 * On every request, check if the token is blacklisted.
 *
 * Storage:
 *   - Primary: Redis (TTL = access token expiration)
 *   - Fallback: In-memory ConcurrentHashMap (if Redis unavailable)
 *
 * Interview answer:
 *   "We use a token blacklist stored in Redis with TTL matching
 *    the token expiration to invalidate access tokens on logout,
 *    while keeping the system stateless for normal operations."
 */
@Component
@Slf4j
public class TokenBlacklist {

    private final RedisTemplate<String, String> redisTemplate;

    // Fallback in-memory blacklist (in case Redis is down)
    private final Set<String> inMemoryBlacklist = ConcurrentHashMap.newKeySet();

    private static final String BLACKLIST_PREFIX = "blacklist:jwt:";
    private static final Duration BLACKLIST_TTL = Duration.ofMinutes(15); // Same as access token expiry

    public TokenBlacklist(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Blacklist a JWT token (called on logout).
     */
    public void blacklist(String token) {
        try {
            redisTemplate.opsForValue().set(
                    BLACKLIST_PREFIX + token,
                    "revoked",
                    BLACKLIST_TTL
            );
            log.debug("Token blacklisted in Redis");
        } catch (Exception e) {
            // Fallback to in-memory
            inMemoryBlacklist.add(token);
            log.warn("Redis unavailable, token blacklisted in-memory: {}", e.getMessage());
        }
    }

    /**
     * Check if a JWT token is blacklisted.
     */
    public boolean isBlacklisted(String token) {
        // Check in-memory first (fast)
        if (inMemoryBlacklist.contains(token)) {
            return true;
        }

        // Check Redis
        try {
            Boolean exists = redisTemplate.hasKey(BLACKLIST_PREFIX + token);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Redis unavailable for blacklist check: {}", e.getMessage());
            return false; // Fail-open: don't block requests if Redis is down
        }
    }
}
