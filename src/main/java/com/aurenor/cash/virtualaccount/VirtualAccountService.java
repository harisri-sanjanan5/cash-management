package com.aurenor.cash.virtualaccount;

import com.aurenor.cash.common.CashException;
import com.aurenor.cash.common.Luhn;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * Issues virtual account numbers and reconciles inbound credits against them.
 *
 * VA number format (10 digits): "88" + 3-digit client code + 4-digit sequence + Luhn check digit.
 * Example: 88 104 0007 c
 */
public class VirtualAccountService {

    static final String PREFIX = "88";

    private final VirtualAccountStore store;
    private final Clock clock;

    public VirtualAccountService(VirtualAccountStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public VirtualAccount open(String clientId, String masterAccountNumber, String clientReference) {
        if (clientId == null || !clientId.matches("CUST-1\\d{3}")) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "clientId must look like CUST-1nnn");
        }
        if (masterAccountNumber == null || !masterAccountNumber.matches("\\d{10}")) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "masterAccountNumber must be 10 digits");
        }
        long sequence = store.nextSequence(clientId);
        if (sequence > 9999) {
            throw new CashException(CashException.Code.CONFLICT, "Client " + clientId + " has used all VA numbers");
        }
        String body = PREFIX + clientId.substring(6) + String.format("%04d", sequence);
        String number = body + Luhn.checkDigit(body);
        return store.save(new VirtualAccount(number, clientId, masterAccountNumber, clientReference,
                VirtualAccount.Status.ACTIVE, clock.instant()));
    }

    public VirtualAccount close(String number) {
        VirtualAccount account = store.findByNumber(number)
                .orElseThrow(() -> new CashException(CashException.Code.NOT_FOUND, "Virtual account " + number + " not found"));
        return store.save(account.close());
    }

    public List<VirtualAccount> forClient(String clientId) {
        return store.findByClient(clientId);
    }

    /**
     * Matches an inbound credit to an active virtual account. Anything that cannot be matched with certainty goes to
     * suspense: misapplying a client's receivable to another client is worse than a short delay.
     */
    public Reconciliation reconcile(InboundCredit credit) {
        Reconciliation result = match(credit);
        store.saveReconciliation(result);
        return result;
    }

    private Reconciliation match(InboundCredit credit) {
        String number = credit.beneficiaryAccount() == null ? "" : credit.beneficiaryAccount().replaceAll("[\\s-]", "");
        if (!number.matches("\\d{10}") || !number.startsWith(PREFIX)) {
            return Reconciliation.suspense(credit, "Not a virtual account number");
        }
        Optional<VirtualAccount> account = store.findByNumber(number);
        if (account.isEmpty()) {
            // Payers often get the last digit wrong; fall back to the number without its check digit.
            account = store.findByClient("CUST-1" + number.substring(2, 5)).stream()
                    .filter(va -> va.number().startsWith(number.substring(0, 9)))
                    .findFirst();
        }
        if (account.isEmpty()) {
            return Reconciliation.suspense(credit, "Unknown virtual account");
        }
        if (account.get().status() != VirtualAccount.Status.ACTIVE) {
            return Reconciliation.suspense(credit, "Virtual account is closed");
        }
        return Reconciliation.matched(credit, account.get());
    }

    public List<Reconciliation> suspense() {
        return store.suspense();
    }
}
