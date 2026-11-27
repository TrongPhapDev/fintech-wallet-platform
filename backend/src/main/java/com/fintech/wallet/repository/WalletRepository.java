package com.fintech.wallet.repository;

import com.fintech.wallet.model.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    Optional<Wallet> findByWalletNumber(String walletNumber);

    boolean existsByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.id = :id")
    Optional<Wallet> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.user.id = :userId")
    Optional<Wallet> findByUserIdForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.walletNumber = :walletNumber")
    Optional<Wallet> findByWalletNumberForUpdate(@Param("walletNumber") String walletNumber);

    @Query("SELECT w.id FROM Wallet w WHERE w.user.id = :userId")
    Optional<Long> findIdByUserId(@Param("userId") Long userId);

    @Query("SELECT w.id FROM Wallet w WHERE w.walletNumber = :walletNumber")
    Optional<Long> findIdByWalletNumber(@Param("walletNumber") String walletNumber);

    @Query("SELECT w.user.id FROM Wallet w WHERE w.walletNumber = :walletNumber")
    Optional<Long> findUserIdByWalletNumber(@Param("walletNumber") String walletNumber);
}
