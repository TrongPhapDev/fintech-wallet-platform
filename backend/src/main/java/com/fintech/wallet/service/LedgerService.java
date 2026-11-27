package com.fintech.wallet.service;

import com.fintech.wallet.enums.ClearingAccount;
import com.fintech.wallet.enums.EntryType;
import com.fintech.wallet.model.LedgerEntry;
import com.fintech.wallet.model.Transaction;
import com.fintech.wallet.model.Wallet;
import com.fintech.wallet.repository.LedgerEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(propagation = Propagation.MANDATORY)
@RequiredArgsConstructor
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;

    public void createTransferEntries(Transaction txn, Wallet source, Wallet destination) {
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, source, EntryType.DEBIT),
                walletEntry(txn, destination, EntryType.CREDIT)));
    }

    public void createDepositEntry(Transaction txn, Wallet wallet) {
        ClearingAccount account = txn.isPayosSimulated()
                ? ClearingAccount.DEMO_DEPOSIT_CLEARING : ClearingAccount.DEPOSIT_CLEARING;
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, wallet, EntryType.CREDIT),
                clearingEntry(txn, account, EntryType.DEBIT)));
    }

    public void createWithdrawalEntry(Transaction txn, Wallet wallet) {
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, wallet, EntryType.DEBIT),
                clearingEntry(txn, ClearingAccount.WITHDRAWAL_CLEARING, EntryType.CREDIT)));
    }

    public void createBillPaymentEntry(Transaction txn, Wallet wallet) {
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, wallet, EntryType.DEBIT),
                clearingEntry(txn, ClearingAccount.DEMO_BILL_PAYMENT_CLEARING, EntryType.CREDIT)));
    }

    public void createSavingsDepositEntry(Transaction txn, Wallet wallet) {
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, wallet, EntryType.DEBIT),
                clearingEntry(txn, ClearingAccount.SAVINGS_POOL_CLEARING, EntryType.CREDIT)));
    }

    public void createSavingsWithdrawalEntry(Transaction txn, Wallet wallet) {
        ledgerEntryRepository.saveAll(List.of(
                walletEntry(txn, wallet, EntryType.CREDIT),
                clearingEntry(txn, ClearingAccount.SAVINGS_POOL_CLEARING, EntryType.DEBIT)));
    }

    private LedgerEntry walletEntry(Transaction txn, Wallet wallet, EntryType type) {
        return LedgerEntry.builder()
                .transaction(txn).wallet(wallet).entryType(type)
                .amount(txn.getAmount()).balanceAfter(wallet.getBalance()).build();
    }

    private LedgerEntry clearingEntry(Transaction txn, ClearingAccount account, EntryType type) {
        return LedgerEntry.builder()
                .transaction(txn).clearingAccount(account).entryType(type)
                .amount(txn.getAmount()).build();
    }
}
