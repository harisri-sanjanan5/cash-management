package com.aurenor.cash.bulk;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A bulk payment file as received from a corporate client, with its items and control totals. */
public record BulkBatch(UUID id, String clientId, String debtorAccount, String fileName, String fileHash,
                        Instant receivedAt, List<BulkPaymentItem> items, int declaredCount, BigDecimal declaredTotal,
                        Status status) {

    public enum Status {
        /** Every line valid and control totals agree: ready to submit. */
        ACCEPTED,
        /** File-level problem (control totals, empty file): nothing will be submitted. */
        REJECTED,
        /** Some lines invalid: valid lines can be submitted on request. */
        PARTIALLY_VALID,
        SUBMITTED
    }

    public long validCount() {
        return items.stream().filter(BulkPaymentItem::isValid).count();
    }

    public BigDecimal validTotal() {
        return items.stream().filter(BulkPaymentItem::isValid).map(BulkPaymentItem::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BulkBatch with(List<BulkPaymentItem> newItems, Status newStatus) {
        return new BulkBatch(id, clientId, debtorAccount, fileName, fileHash, receivedAt, newItems, declaredCount,
                declaredTotal, newStatus);
    }
}
