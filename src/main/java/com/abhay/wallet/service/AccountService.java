package com.abhay.wallet.service;

import com.abhay.wallet.domain.Account;
import com.abhay.wallet.dto.AccountResponse;
import com.abhay.wallet.dto.CreateAccountRequest;
import com.abhay.wallet.dto.LedgerEntryResponse;
import com.abhay.wallet.exception.ApiException;
import com.abhay.wallet.repository.AccountRepository;
import com.abhay.wallet.repository.LedgerEntryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final TransferService transferService;

    public AccountService(AccountRepository accountRepository,
                          LedgerEntryRepository ledgerEntryRepository,
                          TransferService transferService) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.transferService = transferService;
    }

    @Transactional
    public AccountResponse create(CreateAccountRequest request) {
        String owner = request.ownerName().trim();
        if (Account.SYSTEM_OWNER.equalsIgnoreCase(owner)) {
            throw ApiException.badRequest("ownerName is reserved");
        }
        return AccountResponse.from(accountRepository.save(new Account(owner)));
    }

    @Transactional(readOnly = true)
    public AccountResponse get(Long id) {
        return AccountResponse.from(find(id));
    }

    public TransferResult deposit(Long accountId, String idempotencyKey, BigDecimal amount) {
        Account target = find(accountId);
        if (target.isSystemAccount()) {
            throw ApiException.badRequest("Cannot deposit into the system funding account");
        }
        Account system = accountRepository.findByOwnerName(Account.SYSTEM_OWNER)
                .orElseThrow(() -> new IllegalStateException("System funding account is missing"));
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "deposit-" + UUID.randomUUID()
                : idempotencyKey;
        return transferService.transfer(key, system.getId(), accountId, amount, true);
    }

    @Transactional(readOnly = true)
    public Page<LedgerEntryResponse> ledger(Long accountId, Pageable pageable) {
        if (!accountRepository.existsById(accountId)) {
            throw ApiException.notFound("Account " + accountId + " not found");
        }
        return ledgerEntryRepository.findByAccountId(accountId, pageable).map(LedgerEntryResponse::from);
    }

    private Account find(Long id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Account " + id + " not found"));
    }
}
