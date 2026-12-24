package com.aurenor.cash.bulk;

import com.aurenor.cash.adapter.memory.InMemoryStores;
import com.aurenor.cash.common.CashException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BulkPaymentServiceTest {

    static final String GOOD_FILE = """
            payee_name,routing_number,account_number,amount,reference,execution_date
            Lindqvist Irrigation Services,159300266,778812340,4200.00,INV-1184,2026-12-28
            "Marlow & Pike, Architects",164488128,55120098,18250.50,"PO ""88-4412""\",2026-12-28
            Coldwell Valley Land Trust,177022597,90011234,7500.00,DEPOSIT,2026-12-29
            TRAILER,3,29950.50
            """;

    private List<String> submittedKeys;
    private BulkPaymentService service;

    @BeforeEach
    void setUp() {
        submittedKeys = new ArrayList<>();
        BulkPaymentService.PaymentGateway gateway = (key, debtor, item) -> {
            submittedKeys.add(key);
            return new BulkPaymentService.PaymentGateway.Result(true, "pay-" + item.lineNumber(), "ROUTED", null);
        };
        service = new BulkPaymentService(new BulkFileParser(), new InMemoryStores.Batches(), gateway,
                Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void parsesQuotedFieldsAndAcceptsBalancedFile() {
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "payroll.csv", GOOD_FILE);
        assertEquals(BulkBatch.Status.ACCEPTED, batch.status());
        assertEquals(3, batch.items().size());
        assertEquals("Marlow & Pike, Architects", batch.items().get(1).payeeName());
        assertEquals("PO \"88-4412\"", batch.items().get(1).reference());
        assertEquals(new BigDecimal("29950.50"), batch.validTotal());
    }

    @Test
    void controlTotalMismatchRejectsWholeFile() {
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "bad.csv", GOOD_FILE.replace("TRAILER,3,29950.50", "TRAILER,3,29950.51"));
        assertEquals(BulkBatch.Status.REJECTED, batch.status());
        assertThrows(CashException.class, () -> service.submit(batch.id()));
    }

    @Test
    void invalidLinesAreReportedAndSkipped() {
        String file = GOOD_FILE.replace("159300266", "159300267").replace("7500.00", "-7500.00")
                .replace("TRAILER,3,29950.50", "TRAILER,3,14950.50");
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "mixed.csv", file);
        assertEquals(BulkBatch.Status.PARTIALLY_VALID, batch.status());
        assertEquals(List.of("Invalid routing number"), batch.items().get(0).errors());
        assertEquals(1, batch.validCount());

        BulkBatch submitted = service.submit(batch.id());
        assertEquals(List.of(batch.id() + ":3"), submittedKeys);
        assertEquals(BulkPaymentItem.Status.SUBMITTED, submitted.items().get(1).status());
        assertEquals(BulkPaymentItem.Status.INVALID, submitted.items().get(0).status());
    }

    @Test
    void resubmittingTheSameBatchDoesNotPayTwice() {
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "payroll.csv", GOOD_FILE);
        service.submit(batch.id());
        service.submit(batch.id());
        assertEquals(3, submittedKeys.size());
    }

    @Test
    void rejectsMalformedFiles() {
        assertThrows(CashException.class, () -> service.receive("CUST-1005", "4001002005", "x.csv", "hello"));
        assertThrows(CashException.class, () -> service.receive("CUST-1005", "4001002005", "x.csv",
                GOOD_FILE.replace("TRAILER,3,29950.50", "Some Payee,159300266,778812340,1.00,X,2026-12-28")));
    }

    @Test
    void pastDatesAndOverLimitAmountsAreInvalid() {
        String file = GOOD_FILE.replace("2026-12-29", "2026-12-01").replace("4200.00", "1000000.01")
                .replace("TRAILER,3,29950.50", "TRAILER,3,1025751.01");
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "x.csv", file);
        assertTrue(batch.items().get(0).errors().get(0).contains("limit"));
        assertTrue(batch.items().get(2).errors().get(0).contains("past"));
    }

    @Test
    void reportListsEveryLine() {
        BulkBatch batch = service.receive("CUST-1005", "4001002005", "payroll.csv", GOOD_FILE);
        service.submit(batch.id());
        String report = service.report(batch.id());
        assertEquals(4, report.lines().count());
        assertTrue(report.contains("\"Marlow & Pike, Architects\",18250.50,SUBMITTED,pay-3"));
    }
}
