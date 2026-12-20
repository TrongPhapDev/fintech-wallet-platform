package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.WalletPerformanceResponse;
import com.fintech.wallet.dto.response.WalletRecipientResponse;
import com.fintech.wallet.dto.response.WalletResponse;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class WalletService {

    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;

    @Transactional
    public WalletResponse createWallet(Long userId) {
        if (walletRepository.existsByUserId(userId)) {
            throw new DuplicateResourceException("User already has a wallet");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        String walletNumber = generateWalletNumber();

        Wallet wallet = Wallet.builder()
                .user(user)
                .walletNumber(walletNumber)
                .balance(BigDecimal.ZERO)
                .build();

        wallet = walletRepository.save(wallet);
        log.info("Wallet created: {} for user: {}", walletNumber, user.getEmail());

        return WalletResponse.fromEntity(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletByUserId(Long userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));

        return WalletResponse.fromEntity(wallet);
    }

    @Transactional(readOnly = true)
    public WalletRecipientResponse getWalletByNumber(String walletNumber) {
        Wallet wallet = walletRepository.findByWalletNumber(walletNumber)
                .filter(candidate -> candidate.getUser().getRole() == UserRole.USER
                        && Boolean.TRUE.equals(candidate.getUser().getIsActive())
                        && Boolean.TRUE.equals(candidate.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "walletNumber", walletNumber));
        return new WalletRecipientResponse(wallet.getWalletNumber(), wallet.getUser().getFullName());
    }

    private String generateWalletNumber() {
        String uuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        String walletNumber = "WLT-" + uuid;

        while (walletRepository.findByWalletNumber(walletNumber).isPresent()) {
            uuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            walletNumber = "WLT-" + uuid;
        }

        return walletNumber;
    }

    @Transactional(readOnly = true)
    public List<WalletPerformanceResponse> getWalletPerformance(Long userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet", "userId", userId));

        String[] monthNames = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

        ZonedDateTime nowUtc = ZonedDateTime.now(ZoneOffset.UTC);
        int currentYearNum = nowUtc.getYear();

        Instant currentStart = ZonedDateTime.of(currentYearNum, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();
        Instant currentEnd = ZonedDateTime.of(currentYearNum + 1, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();
        Instant lastStart = ZonedDateTime.of(currentYearNum - 1, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();

        BigDecimal[] currentTotals = aggregateByMonth(wallet.getId(), currentStart, currentEnd);
        BigDecimal[] lastTotals = aggregateByMonth(wallet.getId(), lastStart, currentStart);

        int limit = nowUtc.getMonthValue();
        List<WalletPerformanceResponse> performance = new ArrayList<>(limit);
        for (int month = 1; month <= limit; month++) {
            performance.add(WalletPerformanceResponse.builder()
                    .name(monthNames[month - 1])
                    .currentYear(currentTotals[month])
                    .lastYear(lastTotals[month])
                    .build());
        }

        return performance;
    }

    private BigDecimal[] aggregateByMonth(Long walletId, Instant start, Instant end) {
        BigDecimal[] totals = new BigDecimal[13];
        Arrays.fill(totals, BigDecimal.ZERO);
        for (var row : transactionRepository.sumCompletedAmountByMonth(walletId, start, end)) {
            Integer month = row.getMonthNum();
            if (month != null && month >= 1 && month <= 12 && row.getTotalAmount() != null) {
                totals[month] = totals[month].add(row.getTotalAmount());
            }
        }
        return totals;
    }
}
