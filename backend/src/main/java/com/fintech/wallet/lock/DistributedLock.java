package com.fintech.wallet.lock;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedLock {

    /**
     * SpEL expression(s) to resolve the lock keys dynamically from method arguments.
     * Example: {"'wallet:' + #userId", "'wallet:number:' + #request.destinationWalletNumber"}
     */
    String[] keys();

    /**
     * Timeout for waiting to acquire the lock (in seconds).
     * If the lock cannot be acquired within this time, a LockAcquisitionException is thrown.
     */
    long waitTime() default 5;

    /**
     * Maximum duration to hold the lock (in seconds) after successful acquisition.
     * Prevents system deadlocks if the node holding the lock crashes.
     */
    long leaseTime() default 10;
}
