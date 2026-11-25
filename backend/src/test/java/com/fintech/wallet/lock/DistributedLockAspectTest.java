package com.fintech.wallet.lock;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DistributedLockAspectTest {
    @Test
    void springBindsTheAnnotationAndHoldsLocksUntilTheTransactionCommits() {
        try (var context = new AnnotationConfigApplicationContext(TestConfiguration.class)) {
            var locks = context.getBean(RedisDistributedLockManager.class);
            var transactions = context.getBean(PlatformTransactionManager.class);
            var status = new SimpleTransactionStatus();
            when(locks.acquireLock(anyString(), anyString(), eq(Duration.ofSeconds(10)))).thenReturn(true);
            when(transactions.getTransaction(any(TransactionDefinition.class))).thenReturn(status);

            assertThat(context.getBean(LockedOperation.class).run(7L, "recipient")).isEqualTo("recipient");

            var order = inOrder(locks, transactions);
            var owner = ArgumentCaptor.forClass(String.class);
            order.verify(locks).acquireLock(eq("wallet:7"), owner.capture(), eq(Duration.ofSeconds(10)));
            order.verify(locks).acquireLock("wallet:recipient", owner.getValue(), Duration.ofSeconds(10));
            order.verify(transactions).getTransaction(any(TransactionDefinition.class));
            order.verify(transactions).commit(status);
            order.verify(locks).releaseLock("wallet:7", owner.getValue());
            order.verify(locks).releaseLock("wallet:recipient", owner.getValue());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableTransactionManagement
    @Import(DistributedLockAspect.class)
    static class TestConfiguration {
        @Bean
        RedisDistributedLockManager lockManager() {
            return mock(RedisDistributedLockManager.class);
        }

        @Bean
        PlatformTransactionManager transactionManager() {
            return mock(PlatformTransactionManager.class);
        }

        @Bean
        LockedOperation lockedOperation() {
            return new LockedOperation();
        }
    }

    static class LockedOperation {
        @DistributedLock(keys = {"'wallet:' + #recipient", "'wallet:' + #userId"})
        @Transactional
        public String run(Long userId, String recipient) {
            return recipient;
        }
    }
}
