package com.aurenor.cash.bulk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One payment line from a bulk file, with its validation result and, once submitted, the payments-hub outcome.
 */
public record BulkPaymentItem(int lineNumber, String payeeName, String routingNumber, String accountNumber,
                              BigDecimal amount, String reference, LocalDate executionDate, List<String> errors,
                              Status status, String paymentId, String detail) {

    public enum Status { INVALID, VALID, SUBMITTED, REJECTED }

    public boolean isValid() {
        return errors.isEmpty();
    }

    public BulkPaymentItem withOutcome(Status status, String paymentId, String detail) {
        return new BulkPaymentItem(lineNumber, payeeName, routingNumber, accountNumber, amount, reference, executionDate,
                errors, status, paymentId, detail);
    }
}
