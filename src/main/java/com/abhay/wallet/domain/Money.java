package com.abhay.wallet.domain;

import com.abhay.wallet.exception.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {

    public static final int SCALE = 4;

    private Money() {
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE);
    }

    public static BigDecimal normalize(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw ApiException.badRequest("amount must be greater than zero");
        }
        try {
            return value.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("amount supports at most " + SCALE + " decimal places");
        }
    }
}
