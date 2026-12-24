package com.aurenor.cash.sweep;

import com.aurenor.cash.adapter.memory.InMemoryStores;
import com.aurenor.cash.common.CashException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SweepEngineTest {

    private static final String HEADER = "4001002005";
    private static final String EAST = "4001002305";
    private static final String WEST = "4001002405";

    private final SweepEngine engine = new SweepEngine();

    private static SweepRule zba(String id, String participant) {
        return new SweepRule(id, "CUST-1005", HEADER, participant, SweepRule.Type.ZERO_BALANCE, null, "USD", true);
    }

    private static SweepRule target(String id, String participant, String amount) {
        return new SweepRule(id, "CUST-1005", HEADER, participant, SweepRule.Type.TARGET_BALANCE, new BigDecimal(amount),
                "USD", true);
    }

    private static BigDecimal usd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void zeroBalanceConcentratesSurplus() {
        List<SweepTransfer> t = engine.run(List.of(zba("R1", EAST)), Map.of(HEADER, usd("1000.00"), EAST, usd("2500.00")));
        assertEquals(1, t.size());
        assertEquals(SweepTransfer.Direction.CONCENTRATE, t.get(0).direction());
        assertEquals(EAST, t.get(0).fromAccount());
        assertEquals(usd("2500.00"), t.get(0).amount());
    }

    @Test
    void zeroBalanceFundsDeficitFromHeader() {
        List<SweepTransfer> t = engine.run(List.of(zba("R1", EAST)), Map.of(HEADER, usd("5000.00"), EAST, usd("-750.00")));
        assertEquals(SweepTransfer.Direction.FUND, t.get(0).direction());
        assertEquals(HEADER, t.get(0).fromAccount());
        assertEquals(usd("750.00"), t.get(0).amount());
    }

    @Test
    void targetBalanceKeepsTheTarget() {
        List<SweepTransfer> t = engine.run(List.of(target("R1", EAST, "10000.00")),
                Map.of(HEADER, usd("0.00"), EAST, usd("12345.67")));
        assertEquals(usd("2345.67"), t.get(0).amount());
    }

    @Test
    void concentrationsRunBeforeFunding() {
        List<SweepTransfer> t = engine.run(List.of(zba("R1", EAST), zba("R2", WEST)),
                Map.of(HEADER, usd("0.00"), EAST, usd("-300.00"), WEST, usd("800.00")));
        assertEquals(2, t.size());
        assertEquals(SweepTransfer.Direction.CONCENTRATE, t.get(0).direction());
        assertEquals(SweepTransfer.Direction.FUND, t.get(1).direction());
    }

    @Test
    void noTransferWhenAtTargetOrInactive() {
        SweepRule inactive = new SweepRule("R2", "CUST-1005", HEADER, WEST, SweepRule.Type.ZERO_BALANCE, null, "USD", false);
        List<SweepTransfer> t = engine.run(List.of(target("R1", EAST, "500.00"), inactive),
                Map.of(HEADER, usd("100.00"), EAST, usd("500.00"), WEST, usd("900.00")));
        assertTrue(t.isEmpty());
    }

    @Test
    void serviceBooksEachTransferWithStableReference() {
        List<String> booked = new ArrayList<>();
        SweepService.Ledger ledger = new SweepService.Ledger() {
            @Override
            public BigDecimal ledgerBalance(String accountNumber) {
                return accountNumber.equals(EAST) ? usd("2500.00") : usd("100.00");
            }

            @Override
            public void bookTransfer(String ref, LocalDate date, String description, SweepTransfer transfer) {
                booked.add(ref + "|" + transfer.amount().toPlainString());
            }
        };
        SweepService service = new SweepService(new InMemoryStores.SweepRules(), ledger, engine);
        service.addRule(zba("R1", EAST));

        service.execute("CUST-1005", LocalDate.of(2026, 12, 21));

        assertEquals(List.of("sweep:2026-12-21:R1:CONCENTRATE|2500.00"), booked);
    }

    @Test
    void participantCanOnlyBeInOneActiveSweep() {
        SweepService service = new SweepService(new InMemoryStores.SweepRules(), null, engine);
        service.addRule(zba("R1", EAST));
        assertThrows(CashException.class, () -> service.addRule(target("R2", EAST, "100.00")));
        assertThrows(CashException.class, () -> service.addRule(zba("R3", HEADER)));
    }
}
