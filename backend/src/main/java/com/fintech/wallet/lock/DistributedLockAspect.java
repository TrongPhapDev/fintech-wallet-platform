package com.fintech.wallet.lock;

import com.fintech.wallet.exception.LockAcquisitionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.*;

@Aspect
@Component
// Let Spring expose the invocation before binding @annotation, while still locking before the transaction.
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
@RequiredArgsConstructor
@Slf4j
public class DistributedLockAspect {

    private final RedisDistributedLockManager lockManager;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(distributedLock)")
    public Object lock(ProceedingJoinPoint joinPoint, DistributedLock distributedLock) throws Throwable {
        List<String> rawKeys = resolveKeys(joinPoint, distributedLock);
        
        // Remove duplicates and sort keys alphabetically to prevent deadlocks
        List<String> sortedKeys = new ArrayList<>(new LinkedHashSet<>(rawKeys));
        Collections.sort(sortedKeys);

        if (sortedKeys.isEmpty()) {
            return joinPoint.proceed();
        }

        String ownerToken = UUID.randomUUID().toString();
        List<String> acquiredKeys = new ArrayList<>();
        long waitTimeMs = distributedLock.waitTime() * 1000;
        long leaseTimeSeconds = distributedLock.leaseTime();
        long startTime = System.currentTimeMillis();

        boolean allAcquired = false;
        try {
            while (System.currentTimeMillis() - startTime < waitTimeMs) {
                boolean success = true;
                for (String key : sortedKeys) {
                    if (lockManager.acquireLock(key, ownerToken, Duration.ofSeconds(leaseTimeSeconds))) {
                        acquiredKeys.add(key);
                    } else {
                        success = false;
                        break;
                    }
                }

                if (success) {
                    allAcquired = true;
                    break;
                } else {
                    // Release what we acquired so far to avoid locking others during wait
                    releaseLocks(acquiredKeys, ownerToken);
                    acquiredKeys.clear();
                    
                    // Sleep and retry after a short delay (e.g. 50ms)
                    Thread.sleep(50);
                }
            }

            if (!allAcquired) {
                log.warn("Could not acquire locks for keys {} within {}s", sortedKeys, distributedLock.waitTime());
                throw new LockAcquisitionException("System is busy processing transactions for this wallet. Please try again later.");
            }

            return joinPoint.proceed();
        } finally {
            if (allAcquired) {
                releaseLocks(sortedKeys, ownerToken);
            } else {
                releaseLocks(acquiredKeys, ownerToken);
            }
        }
    }

    private void releaseLocks(List<String> keys, String ownerToken) {
        for (String key : keys) {
            try {
                lockManager.releaseLock(key, ownerToken);
            } catch (Exception e) {
                log.error("Failed to release lock for key: {}", key, e);
            }
        }
    }

    private List<String> resolveKeys(ProceedingJoinPoint joinPoint, DistributedLock lockAnnotation) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Object[] args = joinPoint.getArgs();

        EvaluationContext context = new MethodBasedEvaluationContext(
                joinPoint.getTarget(),
                method,
                args,
                nameDiscoverer
        );

        List<String> resolvedKeys = new ArrayList<>();
        for (String keyExpr : lockAnnotation.keys()) {
            String resolved = parser.parseExpression(keyExpr).getValue(context, String.class);
            if (resolved != null && !resolved.trim().isEmpty()) {
                resolvedKeys.add(resolved);
            }
        }
        return resolvedKeys;
    }
}
