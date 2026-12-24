package com.aurenor.cash.bulk;

import com.aurenor.cash.common.AbaRoutingNumber;
import com.aurenor.cash.common.CashException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses the Aurenor bulk payment CSV format:
 *
 * <pre>
 * payee_name,routing_number,account_number,amount,reference,execution_date
 * Lindqvist Irrigation Services,159300266,778812340,4200.00,INV-1184,2026-12-28
 * ...
 * TRAILER,&lt;line count&gt;,&lt;total amount&gt;
 * </pre>
 *
 * Fields may be double-quoted; a quoted field may contain commas and doubled quotes.
 */
public class BulkFileParser {

    static final String HEADER = "payee_name,routing_number,account_number,amount,reference,execution_date";
    static final BigDecimal MAX_ITEM_AMOUNT = new BigDecimal("1000000.00");

    public record Parsed(List<BulkPaymentItem> items, int declaredCount, BigDecimal declaredTotal) {
    }

    public Parsed parse(String content, LocalDate today) {
        List<String> lines = content.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        if (lines.size() < 3) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "File needs a header, at least one payment and a trailer");
        }
        if (!lines.get(0).equalsIgnoreCase(HEADER)) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "Unexpected header; expected: " + HEADER);
        }
        List<String> trailer = split(lines.get(lines.size() - 1));
        if (trailer.size() != 3 || !"TRAILER".equals(trailer.get(0))) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "Last line must be TRAILER,<count>,<total>");
        }
        int declaredCount;
        BigDecimal declaredTotal;
        try {
            declaredCount = Integer.parseInt(trailer.get(1));
            declaredTotal = new BigDecimal(trailer.get(2));
        } catch (NumberFormatException e) {
            throw new CashException(CashException.Code.INVALID_REQUEST, "Trailer count or total is not a number");
        }

        List<BulkPaymentItem> items = new ArrayList<>();
        for (int i = 1; i < lines.size() - 1; i++) {
            items.add(item(i + 1, split(lines.get(i)), today));
        }
        return new Parsed(items, declaredCount, declaredTotal);
    }

    private BulkPaymentItem item(int lineNumber, List<String> f, LocalDate today) {
        List<String> errors = new ArrayList<>();
        if (f.size() != 6) {
            errors.add("Expected 6 fields, found " + f.size());
            return new BulkPaymentItem(lineNumber, null, null, null, BigDecimal.ZERO, null, null, errors,
                    BulkPaymentItem.Status.INVALID, null, null);
        }
        String payee = f.get(0);
        String routing = f.get(1);
        String account = f.get(2);
        BigDecimal amount = BigDecimal.ZERO;
        LocalDate date = null;

        if (payee.isBlank() || payee.length() > 140) {
            errors.add("Payee name must be 1-140 characters");
        }
        if (!AbaRoutingNumber.isValid(routing)) {
            errors.add("Invalid routing number");
        }
        if (!account.matches("\\d{4,17}")) {
            errors.add("Account number must be 4-17 digits");
        }
        try {
            amount = new BigDecimal(f.get(3));
            if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
                errors.add("Amount must be positive with at most two decimals");
            } else if (amount.compareTo(MAX_ITEM_AMOUNT) > 0) {
                errors.add("Amount exceeds the per-payment limit of 1,000,000.00");
            }
        } catch (NumberFormatException e) {
            errors.add("Amount is not a number");
            amount = BigDecimal.ZERO;
        }
        if (f.get(4).length() > 140) {
            errors.add("Reference is limited to 140 characters");
        }
        try {
            date = LocalDate.parse(f.get(5));
            if (date.isBefore(today)) {
                errors.add("Execution date is in the past");
            }
        } catch (DateTimeParseException e) {
            errors.add("Execution date must be yyyy-mm-dd");
        }
        return new BulkPaymentItem(lineNumber, payee, routing, account, amount, f.get(4), date, errors,
                errors.isEmpty() ? BulkPaymentItem.Status.VALID : BulkPaymentItem.Status.INVALID, null, null);
    }

    /** Splits one CSV line, honouring double quotes. */
    static List<String> split(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString().strip());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString().strip());
        return fields;
    }
}
