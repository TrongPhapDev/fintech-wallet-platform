package com.fintech.wallet.controller;

import com.fintech.wallet.exception.BadRequestException;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.service.PayOSService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.payos.PayOS;
import vn.payos.model.webhooks.Webhook;
import vn.payos.model.webhooks.WebhookData;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/payos")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "PayOS Payment Integration")
public class PayOSController {

    private final PayOSService payOSService;
    private final UserRepository userRepository;
    private final PayOS payOS;

    public record CreatePaymentRequest(
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotBlank @Size(max = 2048) String returnUrl,
            @NotBlank @Size(max = 2048) String cancelUrl,
            @NotBlank @Size(max = 64) String idempotencyKey
    ) {}

    public record SimulatePaymentRequest(@NotNull @Positive Long orderCode) {}

    @PostMapping("/create-payment")
    public PayOSService.Checkout createPayment(
            Authentication authentication,
            @Valid @RequestBody CreatePaymentRequest request
    ) {
        return payOSService.createPaymentLink(getUserId(authentication), request.amount(),
                request.returnUrl(), request.cancelUrl(), request.idempotencyKey());
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> handleWebhook(@RequestBody Webhook body) {
        if (!payOSService.isProviderConfigured()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        WebhookData data;
        try {
            data = payOS.webhooks().verify(body);
        } catch (Exception error) {
            log.warn("Rejected an unverifiable PayOS webhook");
            throw new BadRequestException("Invalid PayOS webhook signature.");
        }
        if (data == null) throw new BadRequestException("Missing PayOS webhook data.");
        if (Boolean.TRUE.equals(body.getSuccess()) && "00".equals(data.getCode())
                && !payOSService.confirmVerifiedPayment(data)) {
            // PayOS uses a signed sample callback when registering a webhook.
            log.warn("No matching local checkout for PayOS order {}", data.getOrderCode());
        }
        return ResponseEntity.ok().build();
    }

    @PostMapping("/webhook-simulate")
    public ResponseEntity<Void> simulateWebhook(
            Authentication authentication,
            @Valid @RequestBody SimulatePaymentRequest request
    ) {
        payOSService.simulatePayment(getUserId(authentication), request.orderCode());
        return ResponseEntity.noContent().build();
    }

    private Long getUserId(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .map(User::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
