package com.aurenor.cash.sweep;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes end-of-day sweep transfers from closing balances. Pure function: no I/O, no clock.
 *
 * Concentrations run before funding so that surplus collected from participants is available to fund deficits
 * within the same run.
 */
public class SweepEngine {

    public List<SweepTransfer> run(List<SweepRule> rules, Map<String, BigDecimal> closingBalances) {
        Map<String, BigDecimal> balances = new HashMap<>(closingBalances);
        List<SweepTransfer> concentrations = new ArrayList<>();
        List<SweepTransfer> fundings = new ArrayList<>();

        List<SweepRule> ordered = rules.stream()
                .filter(SweepRule::active)
                .sorted(Comparator.comparing(SweepRule::id))
                .toList();

        for (SweepRule rule : ordered) {
            BigDecimal balance = balances.get(rule.participantAccount());
            if (balance == null) {
                continue;
            }
            BigDecimal difference = balance.subtract(rule.target());
            if (difference.signum() > 0) {
                concentrations.add(new SweepTransfer(rule.id(), rule.participantAccount(), rule.headerAccount(),
                        difference, rule.currency(), SweepTransfer.Direction.CONCENTRATE));
                balances.merge(rule.participantAccount(), difference.negate(), BigDecimal::add);
                balances.merge(rule.headerAccount(), difference, BigDecimal::add);
            }
        }

        for (SweepRule rule : ordered) {
            BigDecimal balance = balances.get(rule.participantAccount());
            if (balance == null) {
                continue;
            }
            BigDecimal deficit = rule.target().subtract(balance);
            if (deficit.signum() > 0) {
                fundings.add(new SweepTransfer(rule.id(), rule.headerAccount(), rule.participantAccount(),
                        deficit, rule.currency(), SweepTransfer.Direction.FUND));
                balances.merge(rule.headerAccount(), deficit.negate(), BigDecimal::add);
                balances.merge(rule.participantAccount(), deficit, BigDecimal::add);
            }
        }

        List<SweepTransfer> all = new ArrayList<>(concentrations);
        all.addAll(fundings);
        return all;
    }
}
