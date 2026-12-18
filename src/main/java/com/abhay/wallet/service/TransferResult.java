package com.abhay.wallet.service;

import com.abhay.wallet.domain.Transfer;

public record TransferResult(Transfer transfer, boolean replayed) {
}
