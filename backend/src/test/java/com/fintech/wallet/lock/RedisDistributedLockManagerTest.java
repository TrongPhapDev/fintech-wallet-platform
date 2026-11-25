package com.fintech.wallet.lock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisDistributedLockManagerTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RedisDistributedLockManager lockManager;

    @Test
    @DisplayName("Should successfully acquire lock when setIfAbsent returns true")
    void acquireLock_Success() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("test-key"), eq("test-val"), any(Duration.class))).thenReturn(true);

        boolean result = lockManager.acquireLock("test-key", "test-val", Duration.ofSeconds(10));

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("Should fail to acquire lock when setIfAbsent returns false")
    void acquireLock_Failure() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("test-key"), eq("test-val"), any(Duration.class))).thenReturn(false);

        boolean result = lockManager.acquireLock("test-key", "test-val", Duration.ofSeconds(10));

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("Should release lock successfully when Lua script returns 1")
    void releaseLock_Success() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("test-val"))).thenReturn(1L);

        boolean result = lockManager.releaseLock("test-key", "test-val");

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("Should fail to release lock when Lua script returns 0")
    void releaseLock_Failure() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("test-val"))).thenReturn(0L);

        boolean result = lockManager.releaseLock("test-key", "test-val");

        assertThat(result).isFalse();
    }
}
