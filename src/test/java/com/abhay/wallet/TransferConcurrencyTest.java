package com.abhay.wallet;

import com.abhay.wallet.domain.EntryType;
import com.abhay.wallet.domain.LedgerEntry;
import com.abhay.wallet.dto.CreateAccountRequest;
import com.abhay.wallet.exception.ApiException;
import com.abhay.wallet.repository.AccountRepository;
import com.abhay.wallet.repository.LedgerEntryRepository;
import com.abhay.wallet.repository.TransferRepository;
import com.abhay.wallet.service.AccountService;
import com.abhay.wallet.service.TransferResult;
import com.abhay.wallet.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class TransferConcurrencyTest {

    @Autowired AccountService accountService;
    @Autowired TransferService transferService;
    @Autowired AccountRepository accountRepository;
    @Autowired TransferRepository transferRepository;
    @Autowired LedgerEntryRepository ledgerEntryRepository;

    @Test
    void competingTransfers_neverOverdrawAndLedgerStaysBalanced() throws Exception {
        Long alice = fundedAccount("alice", "100");
        Long bob = fundedAccount("bob", null);
        String run = UUID.randomUUID().toString();

        List<Object> outcomes = fireSimultaneously(30, i ->
                () -> transferService.transfer("compete-" + run + "-" + i, alice, bob, new BigDecimal("10"), false));

        long success = outcomes.stream().filter(o -> o instanceof TransferResult).count();
        long conflicts = outcomes.stream().filter(o -> isStatus(o, HttpStatus.CONFLICT)).count();
        long insufficient = outcomes.stream().filter(o -> isStatus(o, HttpStatus.UNPROCESSABLE_ENTITY)).count();

        assertThat(success).isBetween(1L, 10L);
        assertThat(success + conflicts + insufficient).as("no unexpected failures: %s", outcomes).isEqualTo(30);

        BigDecimal aliceBalance = balance(alice);
        BigDecimal bobBalance = balance(bob);
        assertThat(aliceBalance).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(aliceBalance).isEqualByComparingTo(BigDecimal.valueOf(100 - 10 * success));
        assertThat(bobBalance).isEqualByComparingTo(BigDecimal.valueOf(10 * success));
        assertThat(aliceBalance.add(bobBalance)).isEqualByComparingTo("100");

        // Ledger replays to exactly the stored balances.
        assertThat(ledgerNet(alice)).isEqualByComparingTo(aliceBalance);
        assertThat(ledgerNet(bob)).isEqualByComparingTo(bobBalance);
    }

    @Test
    void duplicateIdempotencyKeyFiredConcurrently_chargesOnlyOnce() throws Exception {
        Long alice = fundedAccount("alice", "100");
        Long bob = fundedAccount("bob", null);
        String key = "dup-" + UUID.randomUUID();

        List<Object> outcomes = fireSimultaneously(20, i ->
                () -> transferService.transfer(key, alice, bob, new BigDecimal("25"), false));

        List<TransferResult> results = outcomes.stream()
                .filter(o -> o instanceof TransferResult).map(o -> (TransferResult) o).toList();
        outcomes.stream().filter(o -> !(o instanceof TransferResult))
                .forEach(o -> assertThat(isStatus(o, HttpStatus.CONFLICT)).as("unexpected: %s", o).isTrue());

        Set<Long> transferIds = results.stream().map(r -> r.transfer().getId()).collect(Collectors.toSet());
        assertThat(transferIds).hasSize(1);
        assertThat(results.stream().filter(r -> !r.replayed()).count()).isEqualTo(1);

        assertThat(balance(alice)).isEqualByComparingTo("75");
        assertThat(balance(bob)).isEqualByComparingTo("25");
        assertThat(ledgerEntryRepository.countByTransferId(transferIds.iterator().next())).isEqualTo(2);
    }

    @Test
    void retryingSameKeySequentiallyReturnsOriginalAndDebitsOnce() {
        Long alice = fundedAccount("alice", "100");
        Long bob = fundedAccount("bob", null);
        String key = "retry-" + UUID.randomUUID();

        TransferResult first = transferService.transfer(key, alice, bob, new BigDecimal("40"), false);
        TransferResult second = transferService.transfer(key, alice, bob, new BigDecimal("40"), false);

        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.transfer().getId()).isEqualTo(first.transfer().getId());
        assertThat(balance(alice)).isEqualByComparingTo("60");
        assertThat(balance(bob)).isEqualByComparingTo("40");

        assertThatThrownBy(() -> transferService.transfer(key, alice, bob, new BigDecimal("41"), false))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
    }

    @Test
    void insufficientFundsLeavesNoTraceAndNeverGoesNegative() {
        Long alice = fundedAccount("alice", "50");
        Long bob = fundedAccount("bob", null);
        String key = "poor-" + UUID.randomUUID();

        assertThatThrownBy(() -> transferService.transfer(key, alice, bob, new BigDecimal("80"), false))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThat(balance(alice)).isEqualByComparingTo("50");
        assertThat(balance(bob)).isEqualByComparingTo("0");
        assertThat(transferRepository.findByIdempotencyKey(key)).isEmpty(); // rolled back with the transaction
    }

    private Long fundedAccount(String owner, String initialDeposit) {
        Long id = accountService.create(new CreateAccountRequest(owner)).id();
        if (initialDeposit != null) {
            accountService.deposit(id, null, new BigDecimal(initialDeposit));
        }
        return id;
    }

    private BigDecimal balance(Long accountId) {
        return accountRepository.findById(accountId).orElseThrow().getBalance();
    }

    private BigDecimal ledgerNet(Long accountId) {
        BigDecimal net = BigDecimal.ZERO;
        for (LedgerEntry e : ledgerEntryRepository.findByAccountId(accountId, Pageable.unpaged())) {
            net = e.getEntryType() == EntryType.CREDIT ? net.add(e.getAmount()) : net.subtract(e.getAmount());
        }
        return net;
    }

    private static boolean isStatus(Object outcome, HttpStatus status) {
        return outcome instanceof ApiException e && e.getStatus() == status;
    }

    /** Releases all tasks at the same instant and collects each result or exception. */
    private List<Object> fireSimultaneously(int threads, IntFunction<Callable<TransferResult>> taskFactory)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                Callable<TransferResult> task = taskFactory.apply(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return (Object) task.call();
                    } catch (Exception e) {
                        return (Object) e;
                    }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
