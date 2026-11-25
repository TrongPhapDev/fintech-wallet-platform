package com.fintech.wallet.event;

import com.fintech.wallet.model.Transaction;
import org.springframework.context.ApplicationEvent;

public class TransactionCompletedEvent extends ApplicationEvent {
    private final Transaction transaction;

    public TransactionCompletedEvent(Object source, Transaction transaction) {
        super(source);
        this.transaction = transaction;
    }

    public Transaction getTransaction() {
        return transaction;
    }
}
