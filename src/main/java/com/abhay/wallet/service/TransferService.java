package com.abhay.wallet.service;

import com.abhay.wallet.domain.Money;
import com.abhay.wallet.domain.Transfer;
import com.abhay.wallet.exception.ApiException;
import com.abhay.wallet.repository.TransferRepository;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

@Service
public class TransferService {

    static final int MAX_KEY_LENGTH = 100;

    private final TransferRepository transferRepository;
    private final TransferExecutor executor;

    public TransferService(TransferRepository transferRepository, TransferExecutor executor) {
        this.transferRepository = transferRepository;
        this.executor = executor;
    }

    public TransferResult transfer(String key, Long fromId, Long toId, BigDecimal rawAmount, boolean internal) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw ApiException.badRequest("Idempotency-Key must be 1-" + MAX_KEY_LENGTH + " characters");
        }
        BigDecimal amount = Money.normalize(rawAmount);

        Optional<Transfer> existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), fromId, toId, amount);
        }

        try {
            return new TransferResult(executor.execute(key, fromId, toId, amount, internal), false);
        } catch (DataIntegrityViolationException duplicateKey) {
            Transfer winner = transferRepository.findByIdempotencyKey(key)
                    .orElseThrow(() -> ApiException.conflict(
                            "A request with this Idempotency-Key is still in flight; retry shortly"));
            return replay(winner, fromId, toId, amount);
        } catch (ConcurrencyFailureException lockCollision) { // includes optimistic-lock failures
            throw ApiException.conflict(
                    "Concurrent update detected; retry with the same Idempotency-Key");
        }
    }

    private TransferResult replay(Transfer original, Long fromId, Long toId, BigDecimal amount) {
        boolean samePayload = original.getFromAccountId().equals(fromId)
                && original.getToAccountId().equals(toId)
                && original.getAmount().compareTo(amount) == 0;
        if (!samePayload) {
            throw ApiException.unprocessable("Idempotency-Key was already used with a different request");
        }
        return new TransferResult(original, true);
    }
}
