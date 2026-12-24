package com.aurenor.cash.sweep;

import com.aurenor.cash.common.CashException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs sweeps for a client: reads balances, computes transfers, and books them in the ledger. */
public class SweepService {

    /** Port: balances and postings in core-ledger. */
    public interface Ledger {
        BigDecimal ledgerBalance(String accountNumber);

        /** Books one transfer as a balanced journal entry; idempotent on the external reference. */
        void bookTransfer(String externalReference, LocalDate bookingDate, String description, SweepTransfer transfer);
    }

    /** Port: sweep rule configuration. */
    public interface RuleStore {
        List<SweepRule> forClient(String clientId);

        SweepRule save(SweepRule rule);
    }

    private final RuleStore rules;
    private final Ledger ledger;
    private final SweepEngine engine;

    public SweepService(RuleStore rules, Ledger ledger, SweepEngine engine) {
        this.rules = rules;
        this.ledger = ledger;
        this.engine = engine;
    }

    public SweepRule addRule(SweepRule rule) {
        if (rule.headerAccount().equals(rule.participantAccount())) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "Header and participant must differ");
        }
        if (rule.type() == SweepRule.Type.TARGET_BALANCE
                && (rule.targetBalance() == null || rule.targetBalance().signum() < 0)) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "Target balance must be zero or more");
        }
        boolean participantTaken = rules.forClient(rule.clientId()).stream()
                .anyMatch(r -> r.active() && r.participantAccount().equals(rule.participantAccount()));
        if (participantTaken) {
            throw new CashException(CashException.Code.CONFLICT,
                    "Account " + rule.participantAccount() + " already participates in a sweep");
        }
        return rules.save(rule);
    }

    public List<SweepRule> rules(String clientId) {
        return rules.forClient(clientId);
    }

    /** Computes transfers from balances supplied by the caller, without booking anything. */
    public List<SweepTransfer> preview(String clientId, Map<String, BigDecimal> balances) {
        return engine.run(rules.forClient(clientId), balances);
    }

    /** Reads closing balances from the ledger, computes transfers and books them. */
    public List<SweepTransfer> execute(String clientId, LocalDate businessDate) {
        List<SweepRule> clientRules = rules.forClient(clientId);
        Set<String> accounts = new LinkedHashSet<>();
        for (SweepRule rule : clientRules) {
            accounts.add(rule.headerAccount());
            accounts.add(rule.participantAccount());
        }
        Map<String, BigDecimal> balances = new HashMap<>();
        for (String account : accounts) {
            balances.put(account, ledger.ledgerBalance(account));
        }
        List<SweepTransfer> transfers = engine.run(clientRules, balances);
        for (SweepTransfer t : transfers) {
            String reference = "sweep:" + businessDate + ":" + t.ruleId() + ":" + t.direction();
            ledger.bookTransfer(reference, businessDate,
                    (t.direction() == SweepTransfer.Direction.CONCENTRATE ? "SWEEP TO HEADER " : "SWEEP FUNDING FROM HEADER ")
                            + t.toAccount(), t);
        }
        return transfers;
    }
}
