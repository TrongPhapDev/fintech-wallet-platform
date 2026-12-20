package com.fintech.wallet.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TokenBlacklistTest {

    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    @InjectMocks private TokenBlacklist tokenBlacklist;

    @Test
    void blacklistsTokenInRedisWithTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.hasKey("blacklist:jwt:sample-token")).thenReturn(true);

        tokenBlacklist.blacklist("sample-token");

        verify(valueOperations).set("blacklist:jwt:sample-token", "revoked", Duration.ofMinutes(15));
        assertThat(tokenBlacklist.isBlacklisted("sample-token")).isTrue();
    }

    @Test
    void fallsBackToInMemoryWhenRedisIsUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        doThrow(new RuntimeException("Redis down"))
                .when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        tokenBlacklist.blacklist("fallback-token");

        assertThat(tokenBlacklist.isBlacklisted("fallback-token")).isTrue();
    }
}
