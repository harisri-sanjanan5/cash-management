package com.aurenor.cash.virtualaccount;

/** Outcome of matching an inbound credit to a virtual account. Unmatched credits go to suspense for operations. */
public record Reconciliation(InboundCredit credit, Outcome outcome, VirtualAccount matchedAccount, String reason) {

    public enum Outcome { MATCHED, SUSPENSE }

    public static Reconciliation matched(InboundCredit credit, VirtualAccount account) {
        return new Reconciliation(credit, Outcome.MATCHED, account, null);
    }

    public static Reconciliation suspense(InboundCredit credit, String reason) {
        return new Reconciliation(credit, Outcome.SUSPENSE, null, reason);
    }
}
