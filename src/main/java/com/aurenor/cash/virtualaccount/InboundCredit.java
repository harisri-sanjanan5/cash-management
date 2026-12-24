package com.aurenor.cash.virtualaccount;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A credit received on the bank's VA collection account, as reported by the clearing system. */
public record InboundCredit(String id, String beneficiaryAccount, BigDecimal amount, String currency,
                            LocalDate valueDate, String remitterName, String remittanceReference) {
}
