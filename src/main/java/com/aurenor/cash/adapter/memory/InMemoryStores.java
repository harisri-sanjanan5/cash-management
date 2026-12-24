package com.aurenor.cash.adapter.memory;

import com.aurenor.cash.bulk.BulkBatch;
import com.aurenor.cash.bulk.BulkPaymentService;
import com.aurenor.cash.sweep.SweepRule;
import com.aurenor.cash.sweep.SweepService;
import com.aurenor.cash.virtualaccount.Reconciliation;
import com.aurenor.cash.virtualaccount.VirtualAccount;
import com.aurenor.cash.virtualaccount.VirtualAccountStore;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory stores. The service is in pilot: state is lost on restart (see the persistence epic).
 */
public final class InMemoryStores {

    private InMemoryStores() {
    }

    public static class VirtualAccounts implements VirtualAccountStore {
        private final Map<String, VirtualAccount> accounts = new ConcurrentHashMap<>();
        private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();
        private final List<Reconciliation> reconciliations = new CopyOnWriteArrayList<>();

        @Override
        public VirtualAccount save(VirtualAccount account) {
            accounts.put(account.number(), account);
            return account;
        }

        @Override
        public Optional<VirtualAccount> findByNumber(String number) {
            return Optional.ofNullable(accounts.get(number));
        }

        @Override
        public List<VirtualAccount> findByClient(String clientId) {
            return accounts.values().stream()
                    .filter(a -> a.clientId().equals(clientId))
                    .sorted(Comparator.comparing(VirtualAccount::number))
                    .toList();
        }

        @Override
        public long nextSequence(String clientId) {
            return sequences.computeIfAbsent(clientId, k -> new AtomicLong()).incrementAndGet();
        }

        @Override
        public void saveReconciliation(Reconciliation reconciliation) {
            reconciliations.add(reconciliation);
        }

        @Override
        public List<Reconciliation> suspense() {
            return reconciliations.stream().filter(r -> r.outcome() == Reconciliation.Outcome.SUSPENSE).toList();
        }
    }

    public static class SweepRules implements SweepService.RuleStore {
        private final Map<String, SweepRule> rules = new ConcurrentHashMap<>();

        @Override
        public List<SweepRule> forClient(String clientId) {
            return rules.values().stream()
                    .filter(r -> r.clientId().equals(clientId))
                    .sorted(Comparator.comparing(SweepRule::id))
                    .toList();
        }

        @Override
        public SweepRule save(SweepRule rule) {
            rules.put(rule.id(), rule);
            return rule;
        }
    }

    public static class Batches implements BulkPaymentService.BatchStore {
        private final Map<UUID, BulkBatch> batches = new ConcurrentHashMap<>();

        @Override
        public BulkBatch save(BulkBatch batch) {
            batches.put(batch.id(), batch);
            return batch;
        }

        @Override
        public Optional<BulkBatch> find(UUID id) {
            return Optional.ofNullable(batches.get(id));
        }

        @Override
        public List<BulkBatch> forClient(String clientId) {
            return batches.values().stream()
                    .filter(b -> b.clientId().equals(clientId))
                    .sorted(Comparator.comparing(BulkBatch::receivedAt).reversed())
                    .toList();
        }
    }
}
