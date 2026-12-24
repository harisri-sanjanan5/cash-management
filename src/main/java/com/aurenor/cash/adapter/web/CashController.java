package com.aurenor.cash.adapter.web;

import com.aurenor.cash.bulk.BulkBatch;
import com.aurenor.cash.bulk.BulkPaymentService;
import com.aurenor.cash.common.CashException;
import com.aurenor.cash.sweep.SweepRule;
import com.aurenor.cash.sweep.SweepService;
import com.aurenor.cash.sweep.SweepTransfer;
import com.aurenor.cash.virtualaccount.InboundCredit;
import com.aurenor.cash.virtualaccount.Reconciliation;
import com.aurenor.cash.virtualaccount.VirtualAccount;
import com.aurenor.cash.virtualaccount.VirtualAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Cash management", description = "Virtual accounts, liquidity sweeps and bulk payments for corporate clients")
public class CashController {

    private final VirtualAccountService virtualAccounts;
    private final SweepService sweeps;
    private final BulkPaymentService bulkPayments;

    public CashController(VirtualAccountService virtualAccounts, SweepService sweeps, BulkPaymentService bulkPayments) {
        this.virtualAccounts = virtualAccounts;
        this.sweeps = sweeps;
        this.bulkPayments = bulkPayments;
    }

    public record OpenVirtualAccount(@NotBlank String clientId, @NotBlank String masterAccountNumber,
                                     @NotBlank String clientReference) {
    }

    public record NewSweepRule(@NotBlank String id, @NotBlank String clientId, @NotBlank String headerAccount,
                               @NotBlank String participantAccount, @NotNull SweepRule.Type type, BigDecimal targetBalance,
                               @Pattern(regexp = "[A-Z]{3}") String currency) {
    }

    // ------------------------------------------------------------ virtual accounts

    @Operation(summary = "Issue a virtual account number for a client's payer")
    @PostMapping("/virtual-accounts")
    public ResponseEntity<VirtualAccount> open(@Valid @RequestBody OpenVirtualAccount request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                virtualAccounts.open(request.clientId(), request.masterAccountNumber(), request.clientReference()));
    }

    @Operation(summary = "A client's virtual accounts")
    @GetMapping("/virtual-accounts")
    public List<VirtualAccount> virtualAccounts(@RequestParam String clientId) {
        return virtualAccounts.forClient(clientId);
    }

    @Operation(summary = "Close a virtual account")
    @DeleteMapping("/virtual-accounts/{number}")
    public VirtualAccount close(@PathVariable String number) {
        return virtualAccounts.close(number);
    }

    @Operation(summary = "Reconcile an inbound credit against virtual accounts")
    @PostMapping("/inbound-credits")
    public Reconciliation reconcile(@RequestBody InboundCredit credit) {
        return virtualAccounts.reconcile(credit);
    }

    @Operation(summary = "Credits that could not be matched")
    @GetMapping("/suspense")
    public List<Reconciliation> suspense() {
        return virtualAccounts.suspense();
    }

    // ---------------------------------------------------------------------- sweeps

    @Operation(summary = "Add a sweep rule")
    @PostMapping("/sweep-rules")
    public ResponseEntity<SweepRule> addRule(@Valid @RequestBody NewSweepRule r) {
        SweepRule rule = new SweepRule(r.id(), r.clientId(), r.headerAccount(), r.participantAccount(), r.type(),
                r.targetBalance(), r.currency() == null ? "USD" : r.currency(), true);
        return ResponseEntity.status(HttpStatus.CREATED).body(sweeps.addRule(rule));
    }

    @Operation(summary = "A client's sweep rules")
    @GetMapping("/sweep-rules")
    public List<SweepRule> rules(@RequestParam String clientId) {
        return sweeps.rules(clientId);
    }

    @Operation(summary = "Preview sweep transfers for supplied balances (nothing is booked)")
    @PostMapping("/sweeps/preview")
    public List<SweepTransfer> preview(@RequestParam String clientId, @RequestBody Map<String, BigDecimal> balances) {
        return sweeps.preview(clientId, balances);
    }

    @Operation(summary = "Run sweeps: read balances from the ledger and book the transfers")
    @PostMapping("/sweeps/execute")
    public List<SweepTransfer> execute(@RequestParam String clientId,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate businessDate) {
        return sweeps.execute(clientId, businessDate);
    }

    // --------------------------------------------------------------- bulk payments

    @Operation(summary = "Upload a bulk payment file (CSV)")
    @PostMapping(path = "/bulk-payments", consumes = {"text/csv", MediaType.TEXT_PLAIN_VALUE})
    public ResponseEntity<BulkBatch> upload(@RequestParam String clientId, @RequestParam String debtorAccount,
                                            @RequestParam(defaultValue = "upload.csv") String fileName,
                                            @RequestBody String content) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bulkPayments.receive(clientId, debtorAccount, fileName, content));
    }

    @Operation(summary = "A bulk batch with per-line results")
    @GetMapping("/bulk-payments/{id}")
    public BulkBatch batch(@PathVariable UUID id) {
        return bulkPayments.get(id);
    }

    @Operation(summary = "Submit the valid lines of a batch to payments-hub")
    @PostMapping("/bulk-payments/{id}/submission")
    public BulkBatch submit(@PathVariable UUID id) {
        return bulkPayments.submit(id);
    }

    @Operation(summary = "Result report for the client (CSV)")
    @GetMapping(path = "/bulk-payments/{id}/report", produces = "text/csv")
    public ResponseEntity<String> report(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bulk-" + id + "-report.csv\"")
                .body(bulkPayments.report(id));
    }

    // ---------------------------------------------------------------------- errors

    @ExceptionHandler(CashException.class)
    ProblemDetail cash(CashException e) {
        HttpStatus status = switch (e.code()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT, DUPLICATE -> HttpStatus.CONFLICT;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.code().name());
        return problem;
    }
}
