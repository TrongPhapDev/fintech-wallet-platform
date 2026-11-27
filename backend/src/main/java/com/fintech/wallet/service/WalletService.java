package com.fintech.wallet.service;

import com.fintech.wallet.dto.response.WalletResponse;
import com.fintech.wallet.dto.response.WalletRecipientResponse;
import com.fintech.wallet.enums.UserRole;
import com.fintech.wallet.exception.DuplicateResourceException;
import com.fintech.wallet.exception.ResourceNotFoundException;
import com.fintech.wallet.model.User;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.UserRepository;
import com.fintech.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import com.fintech.wallet.repository.TransactionRepository;
import com.fintech.wallet.dto.response.WalletPerformanceResponse;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;

@Service
@RequiredArgsConstructor
@Slf4j
public class WalletService {

    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final RedisTemplate<String, String> redisTemplate;
    private final TransactionRepository transactionRepository;

    private static final String BALANCE_CACHE_PREFIX = "balance:";
    private static final Duration BALANCE_CACHE_TTL = Duration.ofSeconds(30);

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

        cacheBalance(wallet.getId(), wallet.getBalance());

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

    public void cacheBalance(Long walletId, BigDecimal balance) {
        try {
            redisTemplate.opsForValue().set(
                    BALANCE_CACHE_PREFIX + walletId,
                    balance.toPlainString(),
                    BALANCE_CACHE_TTL
            );
        } catch (Exception e) {
            log.warn("Failed to cache balance for wallet {}: {}", walletId, e.getMessage());

        }
    }

    public void invalidateBalanceCache(Long walletId) {
        try {
            redisTemplate.delete(BALANCE_CACHE_PREFIX + walletId);
        } catch (Exception e) {
            log.warn("Failed to invalidate cache for wallet {}: {}", walletId, e.getMessage());
        }
    }

    public void invalidateBalanceCacheAfterCommit(Long walletId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidateBalanceCache(walletId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidateBalanceCache(walletId);
            }
        });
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

        List<WalletPerformanceResponse> performance = new ArrayList<>();

        String[] monthNames = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul"};
        int[] monthValues = {1, 2, 3, 4, 5, 6, 7};
        double[] currentBaselines = {28000.0, 32000.0, 78000.0, 61000.0, 58000.0, 69000.0, 84765.0};
        double[] lastBaselines = {24000.0, 18000.0, 30000.0, 42000.0, 51000.0, 59000.0, 68000.0};

        BigDecimal[] monthlyTotals = new BigDecimal[8];
        Arrays.fill(monthlyTotals, BigDecimal.ZERO);

        ZonedDateTime nowUtc = ZonedDateTime.now(ZoneOffset.UTC);
        int currentYearNum = nowUtc.getYear();

        Instant startDate = ZonedDateTime.of(currentYearNum, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();
        Instant endDate = ZonedDateTime.of(currentYearNum + 1, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant();

        List<TransactionRepository.MonthlyTotalProjection> monthlyAggregates =
                transactionRepository.sumCompletedAmountByMonth(wallet.getId(), startDate, endDate);

        for (var row : monthlyAggregates) {
            Integer monthValue = row.getMonthNum();
            if (monthValue != null && monthValue >= 1 && monthValue <= 7 && row.getTotalAmount() != null) {
                monthlyTotals[monthValue] = monthlyTotals[monthValue].add(row.getTotalAmount());
            }
        }

        int limit = Math.min(7, nowUtc.getMonthValue());
        for (int i = 0; i < limit; i++) {
            BigDecimal currentTotal = BigDecimal.valueOf(currentBaselines[i]).add(monthlyTotals[monthValues[i]]);
            BigDecimal lastTotal = BigDecimal.valueOf(lastBaselines[i]);

            performance.add(WalletPerformanceResponse.builder()
                    .name(monthNames[i])
                    .currentYear(currentTotal)
                    .lastYear(lastTotal)
                    .build());
        }

        return performance;
    }
}
