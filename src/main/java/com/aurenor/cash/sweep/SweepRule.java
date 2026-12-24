package com.aurenor.cash.sweep;

import java.math.BigDecimal;

/**
 * A liquidity sweep between a participant account and the client's header (concentration) account.
 *
 * ZERO_BALANCE: at end of day the participant is brought to zero: surplus swept up, deficit funded from the header.
 * TARGET_BALANCE: the participant is brought to {@code targetBalance}.
 */
public record SweepRule(String id, String clientId, String headerAccount, String participantAccount, Type type,
                        BigDecimal targetBalance, String currency, boolean active) {

    public enum Type { ZERO_BALANCE, TARGET_BALANCE }

    public BigDecimal target() {
        return type == Type.ZERO_BALANCE ? BigDecimal.ZERO : targetBalance;
    }
}
