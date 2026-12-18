package com.abhay.wallet.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record TransferRequest(
        @NotNull Long fromAccountId,
        @NotNull Long toAccountId,
        @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "fromAccountId and toAccountId must differ")
    public boolean isDistinctAccounts() {
        return fromAccountId == null || !fromAccountId.equals(toAccountId);
    }
}
