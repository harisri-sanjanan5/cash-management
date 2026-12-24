package com.aurenor.cash.virtualaccount;

import com.aurenor.cash.adapter.memory.InMemoryStores;
import com.aurenor.cash.common.CashException;
import com.aurenor.cash.common.Luhn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualAccountServiceTest {

    private VirtualAccountService service;

    @BeforeEach
    void setUp() {
        service = new VirtualAccountService(new InMemoryStores.VirtualAccounts(),
                Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC));
    }

    private static InboundCredit credit(String toAccount) {
        return new InboundCredit("IN-1", toAccount, new BigDecimal("1250.00"), "USD", LocalDate.of(2026, 12, 21),
                "Halverson Grocers", "INV 88412");
    }

    @Test
    void issuesSequentialNumbersWithCheckDigit() {
        VirtualAccount first = service.open("CUST-1005", "4001002005", "IRL-CUST-0001");
        VirtualAccount second = service.open("CUST-1005", "4001002005", "IRL-CUST-0002");

        assertTrue(first.number().startsWith("880050001"));
        assertTrue(second.number().startsWith("880050002"));
        assertTrue(Luhn.isValid(first.number()));
        assertTrue(Luhn.isValid(second.number()));
        assertEquals(2, service.forClient("CUST-1005").size());
    }

    @Test
    void rejectsBadClientOrMasterAccount() {
        assertThrows(CashException.class, () -> service.open("ACME", "4001002005", "x"));
        assertThrows(CashException.class, () -> service.open("CUST-1005", "123", "x"));
    }

    @Test
    void exactNumberMatches() {
        VirtualAccount va = service.open("CUST-1005", "4001002005", "IRL-CUST-0001");
        Reconciliation r = service.reconcile(credit(va.number()));
        assertEquals(Reconciliation.Outcome.MATCHED, r.outcome());
        assertEquals("IRL-CUST-0001", r.matchedAccount().clientReference());
    }

    @Test
    void formattingCharactersAreIgnored() {
        VirtualAccount va = service.open("CUST-1005", "4001002005", "IRL-CUST-0001");
        String spaced = va.number().substring(0, 5) + " " + va.number().substring(5);
        assertEquals(Reconciliation.Outcome.MATCHED, service.reconcile(credit(spaced)).outcome());
    }

    @Test
    void unknownAndNonVirtualAccountsGoToSuspense() {
        assertEquals(Reconciliation.Outcome.SUSPENSE, service.reconcile(credit("4001002005")).outcome());
        assertEquals(Reconciliation.Outcome.SUSPENSE, service.reconcile(credit("8800999999")).outcome());
        assertEquals(2, service.suspense().size());
    }

    @Test
    void closedAccountGoesToSuspense() {
        VirtualAccount va = service.open("CUST-1005", "4001002005", "IRL-CUST-0001");
        service.close(va.number());
        Reconciliation r = service.reconcile(credit(va.number()));
        assertEquals(Reconciliation.Outcome.SUSPENSE, r.outcome());
        assertEquals("Virtual account is closed", r.reason());
    }

    @Test
    void luhnDetectsSingleDigitErrors() {
        assertTrue(Luhn.isValid("79927398713"));
        assertFalse(Luhn.isValid("79927398710"));
        assertEquals(3, Luhn.checkDigit("7992739871"));
    }
}
