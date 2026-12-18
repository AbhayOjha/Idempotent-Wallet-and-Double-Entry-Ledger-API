package com.abhay.wallet.web;

import com.abhay.wallet.dto.AccountResponse;
import com.abhay.wallet.dto.CreateAccountRequest;
import com.abhay.wallet.dto.DepositRequest;
import com.abhay.wallet.dto.LedgerEntryResponse;
import com.abhay.wallet.dto.TransferResponse;
import com.abhay.wallet.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @Operation(summary = "Create a wallet account")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse created = accountService.create(request);
        return ResponseEntity.created(URI.create("/api/accounts/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get account details and current balance")
    public AccountResponse get(@PathVariable Long id) {
        return accountService.get(id);
    }

    @PostMapping("/{id}/deposits")
    @Operation(summary = "Deposit funds (balanced ledger entry against the system funding account)")
    public ResponseEntity<TransferResponse> deposit(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        return TransferResponses.of(accountService.deposit(id, idempotencyKey, request.amount()));
    }

    @GetMapping("/{id}/ledger")
    @Operation(summary = "Paginated debit/credit audit history (newest first by default)")
    public PagedModel<LedgerEntryResponse> ledger(
            @PathVariable Long id,
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(accountService.ledger(id, pageable));
    }
}
