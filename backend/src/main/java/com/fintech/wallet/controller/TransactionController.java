package com.fintech.wallet.controller;

import com.fintech.wallet.dto.request.TransferRequest;
import com.fintech.wallet.dto.request.WithdrawRequest;
import com.fintech.wallet.dto.request.BillPaymentRequest;
import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.model.User;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.fintech.wallet.exception.BadRequestException;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Deposit, withdraw, transfer money and view history")
public class TransactionController {

    private final TransactionService transactionService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @PostMapping("/deposit")
    @Operation(summary = "Legacy direct deposits are disabled")
    public ResponseEntity<Map<String, String>> deposit() {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(Map.of("message", "Create a PayOS checkout to deposit money."));
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Withdraw money from your wallet")
    public ResponseEntity<TransactionResponse> withdraw(
            Authentication authentication,
            @RequestHeader(value = "X-Transaction-PIN", required = false) String pinHeader,
            @Valid @RequestBody WithdrawRequest request
    ) {
        verifyTransactionPin(authentication, pinHeader);
        Long userId = getUserIdFromAuth(authentication);
        TransactionResponse response = transactionService.withdraw(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfer money to another wallet")
    public ResponseEntity<TransactionResponse> transfer(
            Authentication authentication,
            @RequestHeader(value = "X-Transaction-PIN", required = false) String pinHeader,
            @Valid @RequestBody TransferRequest request
    ) {
        verifyTransactionPin(authentication, pinHeader);
        Long userId = getUserIdFromAuth(authentication);
        TransactionResponse response = transactionService.transfer(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/pay-bill")
    @Operation(summary = "Pay utility bill from your wallet")
    public ResponseEntity<TransactionResponse> payBill(
            Authentication authentication,
            @RequestHeader(value = "X-Transaction-PIN", required = false) String pinHeader,
            @Valid @RequestBody BillPaymentRequest request
    ) {
        verifyTransactionPin(authentication, pinHeader);
        Long userId = getUserIdFromAuth(authentication);
        TransactionResponse response = transactionService.payBill(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/history")
    @Operation(summary = "Get your transaction history (paginated)")
    public ResponseEntity<Page<TransactionResponse>> getHistory(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable,
            @RequestParam(required = false) com.fintech.wallet.enums.TransactionType type,
            @RequestParam(defaultValue = "") String search
    ) {
        Long userId = getUserIdFromAuth(authentication);
        Page<TransactionResponse> history = transactionService.getTransactionHistory(userId, pageable, type, search);
        return ResponseEntity.ok(history);
    }

    @GetMapping("/{transactionRef}")
    @Operation(summary = "Get a specific transaction by reference")
    public ResponseEntity<TransactionResponse> getTransaction(Authentication authentication, @PathVariable String transactionRef) {
        TransactionResponse response = transactionService.getTransactionByRef(getUserIdFromAuth(authentication), transactionRef);
        return ResponseEntity.ok(response);
    }

    private void verifyTransactionPin(Authentication authentication, String pinHeader) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED));

        if (user.getTransactionPinHash() == null) {
            throw new BadRequestException("Transaction PIN not set. Please set a transaction PIN in settings first.");
        }

        if (pinHeader == null || !pinHeader.matches("[0-9]{6}")) {
            throw new BadRequestException("Transaction PIN is required.");
        }

        if (!passwordEncoder.matches(pinHeader, user.getTransactionPinHash())) {
            throw new BadRequestException("Incorrect transaction PIN.");
        }
    }

    private Long getUserIdFromAuth(Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return user.getId();
    }
}
