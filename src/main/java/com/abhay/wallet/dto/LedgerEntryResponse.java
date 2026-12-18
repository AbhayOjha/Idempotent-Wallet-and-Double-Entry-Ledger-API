package com.abhay.wallet.dto;

import com.abhay.wallet.domain.EntryType;
import com.abhay.wallet.domain.LedgerEntry;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntryResponse(Long id, Long transferId, Long accountId, EntryType entryType,
                                  BigDecimal amount, Instant createdAt) {

    public static LedgerEntryResponse from(LedgerEntry e) {
        return new LedgerEntryResponse(e.getId(), e.getTransferId(), e.getAccountId(), e.getEntryType(),
                e.getAmount(), e.getCreatedAt());
    }
}
