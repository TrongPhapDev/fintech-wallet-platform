package com.fintech.wallet.service;

import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.event.TransactionCompletedEvent;
import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import vn.payos.PayOS;
import vn.payos.model.v2.paymentRequests.CreatePaymentLinkRequest;
import vn.payos.model.v2.paymentRequests.PaymentLinkStatus;
import vn.payos.model.webhooks.WebhookData;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class PayOSService {

    private static final BigDecimal VND_PER_USD = new BigDecimal("25000");

    private final PayOS payOS;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final WalletService walletService;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    @Value("${payos.client-id}")
    private String clientId;

    @Value("${payos.api-key}")
    private String apiKey;

    @Value("${payos.checksum-key}")
    private String checksumKey;

    @Value("${app.demo.enabled:false}")
    private boolean demoEnabled;

    public record Checkout(String orderCode, String checkoutUrl, long amountVnd, boolean simulated) {}

    public boolean isProviderConfigured() {
        return isConfigured(clientId) && isConfigured(apiKey) && isConfigured(checksumKey);
    }

    private boolean isConfigured(String value) {
        return value != null && !value.isBlank() && !"mock".equalsIgnoreCase(value);
    }

    private boolean isSimulationEnabled() {
        return demoEnabled && "mock".equalsIgnoreCase(clientId)
                && "mock".equalsIgnoreCase(apiKey) && "mock".equalsIgnoreCase(checksumKey);
    }

    public Checkout createPaymentLink(Long userId, BigDecimal amountUsd, String returnUrl, String cancelUrl, String key) {
        boolean simulated = isSimulationEnabled();
        if (!simulated && !isProviderConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS payments are unavailable.");
        }

        long amountVnd = amountUsd.multiply(VND_PER_USD).longValueExact();
        String idempotencyKey = "payos:" + userId + ":" + key;

        Transaction transaction = inTransaction(() -> {
            Wallet wallet = walletRepository.findByUserId(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));
            if (wallet.getUser().getRole() != UserRole.USER || !Boolean.TRUE.equals(wallet.getIsActive())
                    || !"USD".equals(wallet.getCurrency())) {
                throw new BadRequestException("PayOS requires an active USD customer wallet.");
            }

            var existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                Transaction existingTxn = existing.get();
                if (!isPayOSDeposit(existingTxn) || !wallet.getId().equals(existingTxn.getDestinationWallet().getId())
                        || existingTxn.getStatus() != TransactionStatus.PENDING
                        || !Objects.equals(existingTxn.getPayosAmountVnd(), amountVnd)
                        || existingTxn.isPayosSimulated() != simulated) {
                    throw new BadRequestException("This checkout request has already been used.");
                }
                return existingTxn;
            }

            return transactionRepository.save(Transaction.builder()
                    .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                    .idempotencyKey(idempotencyKey)
                    .destinationWallet(wallet)
                    .type(TransactionType.DEPOSIT)
                    .status(TransactionStatus.PENDING)
                    .amount(amountUsd)
                    .currency(wallet.getCurrency())
                    .description(simulated ? "PayOS Demo Deposit" : "PayOS Deposit")
                    .payosAmountVnd(amountVnd)
                    .payosSimulated(simulated)
                    .build());
        });

        if (!simulated && transaction.getPayosCheckoutUrl() == null) {
            final Long txnId = transaction.getId();
            try {
                var response = payOS.paymentRequests().create(CreatePaymentLinkRequest.builder()
                        .orderCode(txnId)
                        .amount(amountVnd)
                        .description("Deposit #" + txnId)
                        .returnUrl(returnUrl)
                        .cancelUrl(cancelUrl)
                        .build());

                if (!Objects.equals(response.getOrderCode(), txnId)
                        || !Objects.equals(response.getAmount(), amountVnd)
                        || response.getPaymentLinkId() == null || response.getPaymentLinkId().isBlank()
                        || response.getCheckoutUrl() == null || !response.getCheckoutUrl().startsWith("https://")) {
                    throw new IllegalStateException("Unexpected checkout response");
                }

                String linkId = response.getPaymentLinkId();
                String checkoutUrl = response.getCheckoutUrl();
                transaction = inTransaction(() -> {
                    Transaction managed = transactionRepository.findByIdForPaymentUpdate(txnId)
                            .orElseThrow(() -> new ResourceNotFoundException("PayOS checkout", "orderCode", txnId));
                    managed.setPayosPaymentLinkId(linkId);
                    managed.setPayosCheckoutUrl(checkoutUrl);
                    return transactionRepository.save(managed);
                });
            } catch (Exception error) {
                inTransaction(() -> {
                    transactionRepository.findByIdForPaymentUpdate(txnId).ifPresent(managed -> {
                        if (managed.getStatus() == TransactionStatus.PENDING) {
                            managed.setStatus(TransactionStatus.FAILED);
                            transactionRepository.save(managed);
                        }
                    });
                    return null;
                });
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not create the PayOS checkout.", error);
            }
        }

        return checkout(transaction);
    }

    public boolean confirmVerifiedPayment(WebhookData payment) {
        if (!isProviderConfigured() || payment.getOrderCode() == null || payment.getAmount() == null
                || !"00".equals(payment.getCode()) || !"VND".equals(payment.getCurrency())) {
            throw new BadRequestException("Invalid PayOS payment confirmation.");
        }

        String verifiedLegacyLinkId = resolveLegacyLinkOutsideTransaction(payment);

        return Boolean.TRUE.equals(inTransaction(() -> {
            var checkout = transactionRepository.findByIdForPaymentUpdate(payment.getOrderCode()).filter(this::isPayOSDeposit);
            if (checkout.isEmpty()) return false;
            Transaction transaction = checkout.get();
            if (transaction.isPayosSimulated() || !Objects.equals(transaction.getPayosAmountVnd(), payment.getAmount())) {
                throw new BadRequestException("PayOS confirmation does not match the checkout.");
            }
            if (transaction.getPayosPaymentLinkId() == null) {
                if (verifiedLegacyLinkId == null) {
                    throw new BadRequestException("PayOS could not reconcile this existing checkout.");
                }
                transaction.setPayosPaymentLinkId(verifiedLegacyLinkId);
            } else if (!transaction.getPayosPaymentLinkId().equals(payment.getPaymentLinkId())) {
                throw new BadRequestException("PayOS confirmation does not match the checkout.");
            }
            creditCheckout(transaction, null);
            return true;
        }));
    }

    private String resolveLegacyLinkOutsideTransaction(WebhookData payment) {
        var existing = transactionRepository.findById(payment.getOrderCode()).filter(this::isPayOSDeposit);
        if (existing.isEmpty()) return null;
        Transaction snapshot = existing.get();
        if (snapshot.getPayosPaymentLinkId() != null) return null;
        if (snapshot.isPayosSimulated() || !Objects.equals(snapshot.getPayosAmountVnd(), payment.getAmount())) {
            return null;
        }
        var link = payOS.paymentRequests().get(snapshot.getId());
        if (link == null || link.getStatus() != PaymentLinkStatus.PAID || link.getId() == null
                || !link.getId().equals(payment.getPaymentLinkId())
                || !Objects.equals(link.getOrderCode(), snapshot.getId())
                || !Objects.equals(link.getAmountPaid(), snapshot.getPayosAmountVnd())) {
            throw new BadRequestException("PayOS could not reconcile this existing checkout.");
        }
        return link.getId();
    }

    @Transactional
    public void simulatePayment(Long userId, Long orderCode) {
        if (!isSimulationEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Transaction transaction = getCheckoutForUpdate(orderCode);
        if (!transaction.isPayosSimulated()) {
            throw new ResourceNotFoundException("PayOS checkout", "orderCode", orderCode);
        }
        creditCheckout(transaction, userId);
    }

    private <T> T inTransaction(Supplier<T> action) {
        if (transactionTemplate == null) {
            return action.get();
        }
        return transactionTemplate.execute(status -> action.get());
    }

    private Checkout checkout(Transaction transaction) {
        return new Checkout(String.valueOf(transaction.getId()), transaction.getPayosCheckoutUrl(),
                transaction.getPayosAmountVnd(), transaction.isPayosSimulated());
    }

    private boolean isPayOSDeposit(Transaction transaction) {
        return transaction.getType() == TransactionType.DEPOSIT && transaction.getDestinationWallet() != null
                && transaction.getSourceWallet() == null && transaction.getPayosAmountVnd() != null;
    }

    private Transaction getCheckoutForUpdate(Long orderCode) {
        return transactionRepository.findByIdForPaymentUpdate(orderCode)
                .filter(this::isPayOSDeposit)
                .orElseThrow(() -> new ResourceNotFoundException("PayOS checkout", "orderCode", orderCode));
    }

    private void creditCheckout(Transaction transaction, Long simulatedOwnerId) {
        if (simulatedOwnerId == null && transaction.getStatus() == TransactionStatus.COMPLETED) return;

        Long walletId = transaction.getDestinationWallet().getId();
        Wallet wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "id", walletId));
        if (simulatedOwnerId != null && !simulatedOwnerId.equals(wallet.getUser().getId())) {
            throw new ResourceNotFoundException("PayOS checkout", "orderCode", transaction.getId());
        }
        if (transaction.getStatus() == TransactionStatus.COMPLETED) return;
        if (transaction.getStatus() != TransactionStatus.PENDING) {
            throw new BadRequestException("PayOS checkout is not pending.");
        }
        if (wallet.getUser().getRole() != UserRole.USER || !wallet.getCurrency().equals(transaction.getCurrency())) {
            throw new BadRequestException("The checkout wallet does not match the payment.");
        }

        wallet.setBalance(wallet.getBalance().add(transaction.getAmount()));
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(Instant.now());
        ledgerService.createDepositEntry(transaction, wallet);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    walletService.invalidateBalanceCache(walletId);
                }
            });
        } else {
            walletService.invalidateBalanceCache(walletId);
        }
        eventPublisher.publishEvent(new TransactionCompletedEvent(this, transaction));
    }
}
