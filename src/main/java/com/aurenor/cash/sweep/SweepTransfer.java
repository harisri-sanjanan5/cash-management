package com.aurenor.cash.sweep;

import java.math.BigDecimal;

/** A transfer produced by the sweep engine. Always a positive amount from one account to another. */
public record SweepTransfer(String ruleId, String fromAccount, String toAccount, BigDecimal amount, String currency,
                            Direction direction) {

    public enum Direction {
        /** Participant surplus moved up to the header account. */
        CONCENTRATE,
        /** Header account funds a participant deficit. */
        FUND
    }
}
