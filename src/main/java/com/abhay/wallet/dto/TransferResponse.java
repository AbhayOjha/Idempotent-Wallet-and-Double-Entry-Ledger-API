package com.abhay.wallet.dto;

import com.abhay.wallet.domain.Transfer;
import com.abhay.wallet.domain.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferResponse(Long id, String idempotencyKey, Long fromAccountId, Long toAccountId,
                               BigDecimal amount, TransferStatus status, Instant createdAt) {

    public static TransferResponse from(Transfer t) {
        return new TransferResponse(t.getId(), t.getIdempotencyKey(), t.getFromAccountId(), t.getToAccountId(),
                t.getAmount(), t.getStatus(), t.getCreatedAt());
    }
}
