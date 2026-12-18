package com.abhay.wallet.service;

import com.abhay.wallet.domain.Account;
import com.abhay.wallet.domain.EntryType;
import com.abhay.wallet.domain.LedgerEntry;
import com.abhay.wallet.domain.Transfer;
import com.abhay.wallet.domain.TransferStatus;
import com.abhay.wallet.exception.ApiException;
import com.abhay.wallet.repository.AccountRepository;
import com.abhay.wallet.repository.LedgerEntryRepository;
import com.abhay.wallet.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class TransferExecutor {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public TransferExecutor(AccountRepository accountRepository,
                            TransferRepository transferRepository,
                            LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional
    public Transfer execute(String key, Long fromId, Long toId, BigDecimal amount, boolean internal) {
        if (fromId.equals(toId)) {
            throw ApiException.badRequest("fromAccountId and toAccountId must differ");
        }

        Transfer transfer = transferRepository.saveAndFlush(
                new Transfer(key, fromId, toId, amount, TransferStatus.COMPLETED));

        Map<Long, Account> accounts = new HashMap<>();
        List<Long> sortedIds = Stream.of(fromId, toId).sorted().toList();
        accountRepository.findAllById(sortedIds).forEach(a -> accounts.put(a.getId(), a));
        Account from = require(accounts, fromId);
        Account to = require(accounts, toId);

        if (!internal && (from.isSystemAccount() || to.isSystemAccount())) {
            throw ApiException.badRequest("The system funding account cannot be used in transfers");
        }

        if (!from.isSystemAccount()) {
            if (from.getBalance().compareTo(amount) < 0) {
                throw ApiException.unprocessable("Insufficient funds in account " + fromId);
            }
            from.debit(amount);
        }

        if (!to.isSystemAccount()) {
            to.credit(amount);
        }

        ledgerEntryRepository.saveAll(List.of(
                new LedgerEntry(transfer.getId(), fromId, EntryType.DEBIT, amount),
                new LedgerEntry(transfer.getId(), toId, EntryType.CREDIT, amount)));
        return transfer;
    }

    private static Account require(Map<Long, Account> accounts, Long id) {
        Account account = accounts.get(id);
        if (account == null) {
            throw ApiException.notFound("Account " + id + " not found");
        }
        return account;
    }
}
