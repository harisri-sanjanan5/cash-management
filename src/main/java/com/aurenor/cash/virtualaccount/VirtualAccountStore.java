package com.aurenor.cash.virtualaccount;

import java.util.List;
import java.util.Optional;

/** Port: storage for virtual accounts and reconciliation results. */
public interface VirtualAccountStore {

    VirtualAccount save(VirtualAccount account);

    Optional<VirtualAccount> findByNumber(String number);

    List<VirtualAccount> findByClient(String clientId);

    long nextSequence(String clientId);

    void saveReconciliation(Reconciliation reconciliation);

    List<Reconciliation> suspense();
}
