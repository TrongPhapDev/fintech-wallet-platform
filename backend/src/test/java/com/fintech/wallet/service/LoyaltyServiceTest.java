package com.fintech.wallet.service;

import com.fintech.wallet.dto.event.TransactionEvent;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.repository.LoyaltyPointLedgerRepository;
import com.fintech.wallet.repository.LoyaltyPointsRepository;
import com.fintech.wallet.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoyaltyServiceTest {

    @Mock private LoyaltyPointsRepository loyaltyPointsRepository;
    @Mock private LoyaltyPointLedgerRepository loyaltyPointLedgerRepository;
    @Mock private WalletRepository walletRepository;

    @InjectMocks private LoyaltyService loyaltyService;

    @Test
    void awardsPointsIdempotentlyWithoutLockingWallet() {
        TransactionEvent event = TransactionEvent.builder()
                .transactionRef("TXN-LOYALTY-1")
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .amount(new BigDecimal("150.00"))
                .sourceWalletNumber("WLT-SRC")
                .build();

        when(walletRepository.findUserIdByWalletNumber("WLT-SRC")).thenReturn(Optional.of(42L));
        when(loyaltyPointLedgerRepository.insertIfAbsent(42L, "TXN-LOYALTY-1", 150L, "TRANSFER"))
                .thenReturn(1)
                .thenReturn(0);

        loyaltyService.rewardPointsForTransaction(event);
        loyaltyService.rewardPointsForTransaction(event); // Kafka retry / duplicate

        verify(walletRepository, never()).findByWalletNumberForUpdate(any());
        verify(loyaltyPointsRepository, times(1)).incrementPoints(42L, 150L);
    }

    @Test
    void ignoresSavingsInternalMovements() {
        TransactionEvent event = TransactionEvent.builder()
                .transactionRef("TXN-SAV-1")
                .type(TransactionType.SAVINGS_DEPOSIT)
                .status(TransactionStatus.COMPLETED)
                .amount(new BigDecimal("100.00"))
                .sourceWalletNumber("WLT-SRC")
                .build();

        loyaltyService.rewardPointsForTransaction(event);

        verifyNoInteractions(walletRepository, loyaltyPointLedgerRepository, loyaltyPointsRepository);
    }
}
