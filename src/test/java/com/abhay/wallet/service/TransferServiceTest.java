package com.abhay.wallet.service;

import com.abhay.wallet.domain.Transfer;
import com.abhay.wallet.domain.TransferStatus;
import com.abhay.wallet.exception.ApiException;
import com.abhay.wallet.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    TransferRepository transferRepository;
    @Mock
    TransferExecutor executor;
    @InjectMocks
    TransferService service;

    private final Transfer original =
            new Transfer("k1", 1L, 2L, new BigDecimal("10.0000"), TransferStatus.COMPLETED);

    @Test
    void knownKeyReturnsOriginalWithoutExecutingAgain() {
        when(transferRepository.findByIdempotencyKey("k1")).thenReturn(Optional.of(original));

        TransferResult result = service.transfer("k1", 1L, 2L, new BigDecimal("10"), false);

        assertThat(result.replayed()).isTrue();
        assertThat(result.transfer()).isSameAs(original);
        verifyNoInteractions(executor);
    }

    @Test
    void sameKeyWithDifferentPayloadIsRejected() {
        when(transferRepository.findByIdempotencyKey("k1")).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.transfer("k1", 1L, 2L, new BigDecimal("99"), false))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        verifyNoInteractions(executor);
    }

    @Test
    void losingTheUniqueKeyRaceReturnsTheWinnersResult() {
        when(transferRepository.findByIdempotencyKey("k1"))
                .thenReturn(Optional.empty(), Optional.of(original));
        when(executor.execute(eq("k1"), eq(1L), eq(2L), any(), eq(false)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        TransferResult result = service.transfer("k1", 1L, 2L, new BigDecimal("10"), false);

        assertThat(result.replayed()).isTrue();
        assertThat(result.transfer()).isSameAs(original);
    }

    @Test
    void optimisticLockCollisionBecomesConflict() {
        when(transferRepository.findByIdempotencyKey("k1")).thenReturn(Optional.empty());
        when(executor.execute(eq("k1"), eq(1L), eq(2L), any(), eq(false)))
                .thenThrow(new OptimisticLockingFailureException("version mismatch"));

        assertThatThrownBy(() -> service.transfer("k1", 1L, 2L, new BigDecimal("10"), false))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void rejectsMoreThanFourDecimalPlaces() {
        assertThatThrownBy(() -> service.transfer("k1", 1L, 2L, new BigDecimal("1.00001"), false))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(executor);
    }
}
