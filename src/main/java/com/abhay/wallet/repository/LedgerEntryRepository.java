package com.abhay.wallet.repository;

import com.abhay.wallet.domain.LedgerEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    Page<LedgerEntry> findByAccountId(Long accountId, Pageable pageable);

    long countByTransferId(Long transferId);
}
