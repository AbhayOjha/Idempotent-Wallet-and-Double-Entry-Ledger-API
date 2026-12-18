package com.abhay.wallet.web;

import com.abhay.wallet.dto.TransferResponse;
import com.abhay.wallet.service.TransferResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

final class TransferResponses {

    private TransferResponses() {
    }

//     201 for a newly created transfer
//     200 + Idempotent-Replayed header when the original is returned.
    static ResponseEntity<TransferResponse> of(TransferResult result) {
        TransferResponse body = TransferResponse.from(result.transfer());
        if (result.replayed()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
