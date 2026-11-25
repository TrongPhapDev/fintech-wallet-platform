package com.fintech.wallet.controller;

import com.fintech.wallet.dto.response.TransactionResponse;
import com.fintech.wallet.dto.response.UserResponse;
import com.fintech.wallet.enums.TransactionStatus;
import com.fintech.wallet.enums.TransactionType;
import com.fintech.wallet.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Admin-only endpoints for monitoring and management")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/users")
    @Operation(summary = "Get all users (paginated) with optional search/filters")
    public ResponseEntity<Page<UserResponse>> getAllUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) com.fintech.wallet.enums.UserRole role,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(adminService.getAllUsers(search, role, isActive, pageable));
    }

    @GetMapping("/transactions")
    @Operation(summary = "Get all transactions (paginated) with optional filters")
    public ResponseEntity<Page<TransactionResponse>> getAllTransactions(
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(adminService.getAllTransactions(type, status, startDate, endDate, pageable));
    }

    @GetMapping("/suspicious")
    @Operation(summary = "Detect suspicious activity (high-value transactions)")
    public ResponseEntity<List<TransactionResponse>> getSuspiciousActivity() {
        return ResponseEntity.ok(adminService.detectSuspiciousActivity());
    }

    @GetMapping("/stats")
    @Operation(summary = "Get dashboard statistics")
    public ResponseEntity<AdminService.DashboardStats> getStats() {
        return ResponseEntity.ok(adminService.getDashboardStats());
    }

    @PostMapping("/users/{userId}/toggle-status")
    @Operation(summary = "Toggle user active/deactive status")
    public ResponseEntity<UserResponse> toggleUserStatus(@PathVariable Long userId) {
        return ResponseEntity.ok(adminService.toggleUserStatus(userId));
    }

    @GetMapping("/wallets/{walletNumber}/owner")
    @Operation(summary = "Get user profile details by wallet number (admin only)")
    public ResponseEntity<UserResponse> getUserByWalletNumber(@PathVariable String walletNumber) {
        return ResponseEntity.ok(adminService.getUserByWalletNumber(walletNumber));
    }
}
