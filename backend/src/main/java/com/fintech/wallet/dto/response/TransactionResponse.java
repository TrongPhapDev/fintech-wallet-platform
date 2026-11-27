package com.fintech.wallet.dto.response;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.model.Transaction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransactionResponse {
    private Long id;
    private String transactionRef;
    private String sourceWalletNumber;
    private String destinationWalletNumber;
    private TransactionType type;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String description;
    private Instant createdAt;

    public static TransactionResponse fromEntity(Transaction txn) {
        return TransactionResponse.builder()
                .id(txn.getId())
                .transactionRef(txn.getTransactionRef())
                .sourceWalletNumber(
                        txn.getSourceWallet() != null ? txn.getSourceWallet().getWalletNumber() : null
                )
                .destinationWalletNumber(
                        txn.getDestinationWallet() != null ? txn.getDestinationWallet().getWalletNumber() : null
                )
                .type(txn.getType())
                .status(txn.getStatus())
                .amount(txn.getAmount())
                .currency(txn.getCurrency())
                .description(txn.getDescription())
                .createdAt(txn.getCreatedAt())
                .build();
    }
}
