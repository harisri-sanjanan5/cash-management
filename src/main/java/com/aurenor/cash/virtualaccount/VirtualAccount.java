package com.aurenor.cash.virtualaccount;

import java.time.Instant;

/**
 * A virtual account number issued to a corporate client. Funds sent to it land in the client's real (master)
 * account, tagged with the client's own reference, so receivables reconcile automatically.
 *
 * @param clientReference the client's identifier for whoever pays into this VA (e.g. their customer number)
 */
public record VirtualAccount(String number, String clientId, String masterAccountNumber, String clientReference,
                             Status status, Instant openedAt) {

    public enum Status { ACTIVE, CLOSED }

    public VirtualAccount close() {
        return new VirtualAccount(number, clientId, masterAccountNumber, clientReference, Status.CLOSED, openedAt);
    }
}
