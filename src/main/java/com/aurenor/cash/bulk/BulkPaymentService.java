package com.aurenor.cash.bulk;

import com.aurenor.cash.common.CashException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Receives bulk payment files, validates them line by line and against their control totals, and submits valid
 * payments to payments-hub.
 */
public class BulkPaymentService {

    /** Port: payments-hub. */
    public interface PaymentGateway {
        Result submit(String idempotencyKey, String debtorAccount, BulkPaymentItem item);

        record Result(boolean accepted, String paymentId, String status, String detail) {
        }
    }

    /** Port: batch storage. */
    public interface BatchStore {
        BulkBatch save(BulkBatch batch);

        Optional<BulkBatch> find(UUID id);

        List<BulkBatch> forClient(String clientId);
    }

    private final BulkFileParser parser;
    private final BatchStore store;
    private final PaymentGateway gateway;
    private final Clock clock;

    public BulkPaymentService(BulkFileParser parser, BatchStore store, PaymentGateway gateway, Clock clock) {
        this.parser = parser;
        this.store = store;
        this.gateway = gateway;
        this.clock = clock;
    }

    public BulkBatch receive(String clientId, String debtorAccount, String fileName, String content) {
        BulkFileParser.Parsed parsed = parser.parse(content, LocalDate.now(clock));
        BigDecimal lineTotal = parsed.items().stream().map(BulkPaymentItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);

        BulkBatch.Status status;
        if (parsed.declaredCount() != parsed.items().size() || parsed.declaredTotal().compareTo(lineTotal) != 0) {
            status = BulkBatch.Status.REJECTED;
        } else if (parsed.items().stream().allMatch(BulkPaymentItem::isValid)) {
            status = BulkBatch.Status.ACCEPTED;
        } else {
            status = BulkBatch.Status.PARTIALLY_VALID;
        }
        BulkBatch batch = new BulkBatch(UUID.randomUUID(), clientId, debtorAccount, fileName, sha256(content),
                clock.instant(), parsed.items(), parsed.declaredCount(), parsed.declaredTotal(), status);
        return store.save(batch);
    }

    /**
     * Submits the valid items of an accepted or partially valid batch. Each item uses a stable idempotency key
     * ({@code batchId:lineNumber}), so a retried submission never pays twice.
     */
    public BulkBatch submit(UUID batchId) {
        BulkBatch batch = get(batchId);
        if (batch.status() == BulkBatch.Status.REJECTED) {
            throw new CashException(CashException.Code.CONFLICT, "Batch was rejected and cannot be submitted");
        }
        if (batch.status() == BulkBatch.Status.SUBMITTED) {
            return batch;
        }
        List<BulkPaymentItem> results = new ArrayList<>();
        for (BulkPaymentItem item : batch.items()) {
            if (!item.isValid()) {
                results.add(item);
                continue;
            }
            PaymentGateway.Result r = gateway.submit(batch.id() + ":" + item.lineNumber(), batch.debtorAccount(), item);
            results.add(item.withOutcome(r.accepted() ? BulkPaymentItem.Status.SUBMITTED : BulkPaymentItem.Status.REJECTED,
                    r.paymentId(), r.status() + (r.detail() == null ? "" : ": " + r.detail())));
        }
        return store.save(batch.with(results, BulkBatch.Status.SUBMITTED));
    }

    public BulkBatch get(UUID id) {
        return store.find(id).orElseThrow(() -> new CashException(CashException.Code.NOT_FOUND, "Batch " + id + " not found"));
    }

    public List<BulkBatch> forClient(String clientId) {
        return store.forClient(clientId);
    }

    /** Result report for the client, one row per line, suitable for opening in a spreadsheet. */
    public String report(UUID id) {
        BulkBatch batch = get(id);
        StringBuilder csv = new StringBuilder("line,payee_name,amount,status,payment_id,detail\n");
        for (BulkPaymentItem item : batch.items()) {
            String detail = item.isValid() ? (item.detail() == null ? "" : item.detail()) : String.join("; ", item.errors());
            csv.append(item.lineNumber()).append(',')
                    .append(quote(item.payeeName())).append(',')
                    .append(item.amount().toPlainString()).append(',')
                    .append(item.status()).append(',')
                    .append(item.paymentId() == null ? "" : item.paymentId()).append(',')
                    .append(quote(detail)).append('\n');
        }
        return csv.toString();
    }

    private static String quote(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    static String sha256(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
