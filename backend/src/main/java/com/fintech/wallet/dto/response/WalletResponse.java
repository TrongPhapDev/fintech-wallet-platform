package com.fintech.wallet.dto.response;

import com.fintech.wallet.model.Wallet;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalletResponse {
    private Long id;
    private String walletNumber;
    private String currency;
    private BigDecimal balance;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private String ownerFullName;

    public static WalletResponse fromEntity(Wallet wallet) {
        return WalletResponse.builder()
                .id(wallet.getId())
                .walletNumber(wallet.getWalletNumber())
                .currency(wallet.getCurrency())
                .balance(wallet.getBalance())
                .isActive(wallet.getIsActive())
                .createdAt(wallet.getCreatedAt())
                .ownerFullName(wallet.getUser() != null ? wallet.getUser().getFullName() : null)
                .build();
    }
}
