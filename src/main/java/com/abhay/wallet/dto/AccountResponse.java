package com.abhay.wallet.dto;

import com.abhay.wallet.domain.Account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(Long id, String ownerName, BigDecimal balance, Long version, Instant createdAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getOwnerName(), a.getBalance(), a.getVersion(), a.getCreatedAt());
    }
}
