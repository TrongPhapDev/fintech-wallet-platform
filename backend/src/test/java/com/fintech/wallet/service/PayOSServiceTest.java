package com.fintech.wallet.service;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import vn.payos.PayOS;
import vn.payos.model.webhooks.WebhookData;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayOSServiceTest {

    @Mock private PayOS payOS;
    @Mock private WalletRepository wallets;
    @Mock private TransactionRepository transactions;
    @Mock private LedgerService ledger;
    @Mock private WalletService walletService;
    @Mock private ApplicationEventPublisher publisher;
    @InjectMocks private PayOSService service;

    private final Wallet wallet = Wallet.builder().id(8L).user(User.builder().id(4L).build())
            .currency("USD").balance(BigDecimal.ZERO).build();

    @Test
    void createsPendingDemoCheckoutAndReturnsSameOrderOnRetry() {
        configure("mock", true);
        when(wallets.findIdByUserId(4L)).thenReturn(Optional.of(8L));
        when(wallets.findByIdForUpdate(8L)).thenReturn(Optional.of(wallet));
        when(transactions.save(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction checkout = invocation.getArgument(0);
            checkout.setId(25L);
            when(transactions.findByIdempotencyKey(checkout.getIdempotencyKey())).thenReturn(Optional.of(checkout));
            assertThat(checkout.getStatus()).isEqualTo(TransactionStatus.PENDING);
            return checkout;
        });
        BigDecimal amount = new BigDecimal("1.50");
        var first = service.createPaymentLink(4L, amount, "return", "cancel", "request");
        var retry = service.createPaymentLink(4L, amount, "return", "cancel", "request");
        assertThat(first).isEqualTo(new PayOSService.Checkout("25", null, 37500, true));
        assertThat(retry).isEqualTo(first);
        assertThat(wallet.getBalance()).isZero();
        verify(transactions).save(any(Transaction.class));
        verifyNoInteractions(ledger, payOS);
    }

    @Test
    void simulationRequiresBothDemoModeAndOrderOwner() {
        configure("mock", false);
        assertThatThrownBy(() -> service.simulatePayment(4L, 25L)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(transactions);

        configure("mock", true);
        Transaction checkout = checkout(true);
        when(transactions.findByIdForPaymentUpdate(25L)).thenReturn(Optional.of(checkout));
        when(wallets.findByIdForUpdate(8L)).thenReturn(Optional.of(wallet));
        assertThatThrownBy(() -> service.simulatePayment(5L, 25L)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(checkout.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(wallet.getBalance()).isZero();
        verifyNoInteractions(ledger);
    }

    @Test
    void signedDataMustMatchTheRecordedAmountCurrencyAndPaymentLink() {
        configure("configured-for-test", false);
        when(transactions.findByIdForPaymentUpdate(25L)).thenReturn(Optional.of(checkout(false)));
        assertThatThrownBy(() -> service.confirmVerifiedPayment(payment(1L, "VND", "link")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.confirmVerifiedPayment(payment(25000L, "USD", "link")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.confirmVerifiedPayment(payment(25000L, "VND", "different-link")))
                .isInstanceOf(BadRequestException.class);
        assertThat(wallet.getBalance()).isZero();
        verifyNoInteractions(ledger);
    }

    @Test
    void creditsAValidPendingPaymentExactlyOnceAndInvalidatesAfterCommit() {
        configure("configured-for-test", false);
        var checkout = checkout(false);
        when(transactions.findByIdForPaymentUpdate(25L)).thenReturn(Optional.of(checkout));
        when(wallets.findByIdForUpdate(8L)).thenReturn(Optional.of(wallet));

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.confirmVerifiedPayment(payment(25000L, "VND", "link"));
            service.confirmVerifiedPayment(payment(25000L, "VND", "link"));
            assertThat(wallet.getBalance()).isEqualByComparingTo(BigDecimal.ONE);
            assertThat(checkout.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
            verify(ledger).createDepositEntry(checkout, wallet);
            verify(wallets).findByIdForUpdate(8L);
            verifyNoInteractions(walletService);
            TransactionSynchronizationManager.getSynchronizations().forEach(callback -> callback.afterCommit());
            verify(walletService).invalidateBalanceCache(8L);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void rejectsNonDepositAndFailedOrders() {
        configure("configured-for-test", false);
        var checkout = checkout(false);
        checkout.setType(TransactionType.TRANSFER);
        when(transactions.findByIdForPaymentUpdate(25L)).thenReturn(Optional.of(checkout));
        var payment = payment(25000L, "VND", "link");
        assertThat(service.confirmVerifiedPayment(payment)).isFalse();
        checkout.setType(TransactionType.DEPOSIT);
        checkout.setStatus(TransactionStatus.FAILED);
        when(wallets.findByIdForUpdate(8L)).thenReturn(Optional.of(wallet));
        assertThatThrownBy(() -> service.confirmVerifiedPayment(payment)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ledger);
    }

    private void configure(String key, boolean demo) {
        ReflectionTestUtils.setField(service, "clientId", key);
        ReflectionTestUtils.setField(service, "apiKey", key);
        ReflectionTestUtils.setField(service, "checksumKey", key);
        ReflectionTestUtils.setField(service, "demoEnabled", demo);
    }

    private Transaction checkout(boolean simulated) {
        return Transaction.builder().id(25L).destinationWallet(wallet).amount(BigDecimal.ONE)
                .currency("USD").type(TransactionType.DEPOSIT).status(TransactionStatus.PENDING)
                .payosAmountVnd(25000L).payosPaymentLinkId(simulated ? null : "link")
                .payosSimulated(simulated).build();
    }

    private WebhookData payment(Long amount, String currency, String link) {
        WebhookData payment = new WebhookData();
        payment.setOrderCode(25L);
        payment.setAmount(amount);
        payment.setCurrency(currency);
        payment.setCode("00");
        payment.setPaymentLinkId(link);
        return payment;
    }
}
