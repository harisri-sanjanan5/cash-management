package com.aurenor.cash.adapter.clients;

import com.aurenor.cash.bulk.BulkPaymentItem;
import com.aurenor.cash.bulk.BulkPaymentService;
import com.aurenor.cash.sweep.SweepService;
import com.aurenor.cash.sweep.SweepTransfer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Adapters to core-ledger and payments-hub. "stub" implementations let the service run alone for demos and tests;
 * "live" implementations call the real services over HTTP.
 */
public final class Integrations {

    private Integrations() {
    }

    /** Ledger backed by a map of synthetic balances. Booked transfers adjust them. */
    public static class StubLedger implements SweepService.Ledger {
        private final Map<String, BigDecimal> balances = new ConcurrentHashMap<>(Map.of(
                "4001002005", new BigDecimal("2310774.90"),
                "4001002305", new BigDecimal("5000000.00"),
                "4001002405", new BigDecimal("-18250.00"),
                "4001002505", new BigDecimal("74210.33")));

        @Override
        public BigDecimal ledgerBalance(String accountNumber) {
            return balances.getOrDefault(accountNumber, BigDecimal.ZERO);
        }

        @Override
        public void bookTransfer(String externalReference, LocalDate bookingDate, String description, SweepTransfer t) {
            balances.merge(t.fromAccount(), t.amount().negate(), BigDecimal::add);
            balances.merge(t.toAccount(), t.amount(), BigDecimal::add);
        }
    }

    /** core-ledger over HTTP. */
    public static class LedgerClient implements SweepService.Ledger {
        private final RestClient http;

        public LedgerClient(RestClient http) {
            this.http = http;
        }

        record AccountView(String accountNumber, String ledgerBalance) {
        }

        record PostingLine(String accountNumber, String side, BigDecimal amount, String currency) {
        }

        record JournalEntryRequest(String externalReference, LocalDate bookingDate, String description,
                                   List<PostingLine> postings) {
        }

        @Override
        public BigDecimal ledgerBalance(String accountNumber) {
            AccountView view = http.get().uri("/api/v1/accounts/{n}", accountNumber).retrieve().body(AccountView.class);
            if (view == null) {
                throw new IllegalStateException("core-ledger returned no account " + accountNumber);
            }
            return new BigDecimal(view.ledgerBalance());
        }

        @Override
        public void bookTransfer(String externalReference, LocalDate bookingDate, String description, SweepTransfer t) {
            JournalEntryRequest body = new JournalEntryRequest(externalReference, bookingDate, description, List.of(
                    new PostingLine(t.fromAccount(), "DEBIT", t.amount(), t.currency()),
                    new PostingLine(t.toAccount(), "CREDIT", t.amount(), t.currency())));
            http.post().uri("/api/v1/journal-entries").header("X-Caller", "cash-management").body(body)
                    .retrieve().toBodilessEntity();
        }
    }

    /** Accepts every payment and returns a fresh ID. */
    public static class StubPaymentGateway implements BulkPaymentService.PaymentGateway {
        @Override
        public Result submit(String idempotencyKey, String debtorAccount, BulkPaymentItem item) {
            return new Result(true, UUID.nameUUIDFromBytes(idempotencyKey.getBytes()).toString(), "ROUTED", "stub");
        }
    }

    /** payments-hub over HTTP. */
    public static class PaymentsHubClient implements BulkPaymentService.PaymentGateway {
        private final RestClient http;
        private final String debtorName;

        public PaymentsHubClient(RestClient http, String debtorName) {
            this.http = http;
            this.debtorName = debtorName;
        }

        record Party(String name, String country) {
        }

        record Account(String accountNumber, String routingNumber) {
        }

        record PaymentRequest(String endToEndId, Party debtor, Account debtorAccount, Party creditor, Account creditorAccount,
                              BigDecimal amount, String currency, LocalDate requestedExecutionDate,
                              String remittanceInformation) {
        }

        record PaymentResponse(String id, String status, String rejectionReason) {
        }

        @Override
        public Result submit(String idempotencyKey, String debtorAccount, BulkPaymentItem item) {
            String endToEndId = "BLK" + Integer.toHexString(idempotencyKey.hashCode()) + "-" + item.lineNumber();
            PaymentRequest body = new PaymentRequest(endToEndId, new Party(debtorName, "US"),
                    new Account(debtorAccount, "152073419"), new Party(item.payeeName(), "US"),
                    new Account(item.accountNumber(), item.routingNumber()), item.amount(), "USD", item.executionDate(),
                    item.reference());
            try {
                PaymentResponse response = http.post().uri("/api/v1/payments")
                        .header("Idempotency-Key", idempotencyKey)
                        .header("X-Actor-Id", "cash-management")
                        .header("X-Actor-Type", "SYSTEM")
                        .body(body).retrieve().body(PaymentResponse.class);
                if (response == null) {
                    return new Result(false, null, "ERROR", "Empty response from payments-hub");
                }
                boolean accepted = !"REJECTED".equals(response.status());
                return new Result(accepted, response.id(), response.status(), response.rejectionReason());
            } catch (RestClientResponseException e) {
                return new Result(false, null, "ERROR", "payments-hub returned " + e.getStatusCode().value());
            }
        }
    }
}
