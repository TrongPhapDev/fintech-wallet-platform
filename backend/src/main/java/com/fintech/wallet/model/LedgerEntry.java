package com.fintech.wallet.model;

import com.fintech.wallet.enums.EntryType;
import com.fintech.wallet.enums.ClearingAccount;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Immutable ledger entry — double-entry accounting.
 * Each Transaction creates exactly 2 LedgerEntries:
 *   - DEBIT  (money leaves a wallet)
 *   - CREDIT (money enters a wallet)
 *
 * RULE: Ledger entries are NEVER updated or deleted.
 * Reversals are handled by creating new compensating entries.
 */
@Entity
@Table(name = "ledger_entries")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", nullable = false)
    private Transaction transaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wallet_id")
    private Wallet wallet;

    @Enumerated(EnumType.STRING)
    @Column(name = "clearing_account", length = 40)
    private ClearingAccount clearingAccount;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 10)
    private EntryType entryType;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /**
     * Snapshot of the wallet balance AFTER this entry was applied.
     * Clearing accounts have no wallet balance snapshot.
     */
    @Column(name = "balance_after", precision = 19, scale = 4)
    private BigDecimal balanceAfter;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // NOTE: No setters — ledger entries are immutable by design
}
