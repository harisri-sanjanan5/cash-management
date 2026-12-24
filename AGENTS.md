# AGENTS.md

Rules for AI coding agents working in `cash-management`, Aurenor Bank's corporate cash management service. It
decides whose money an inbound credit is, moves balances between a client's accounts every night, and turns client
files into outgoing payments. A wrong match, a wrong sweep or a duplicate file is a real loss for a real client.

## What an agent may do

- Pick up issues labelled `agent-ready`. One issue per branch (`agent/<issue>-<slug>`), one branch per PR.
- Change code, tests and docs needed for the issue. Add ADRs under `docs/adr/` for design decisions.
- Add adapters behind the existing ports (`VirtualAccountStore`, `SweepService.Ledger`, `SweepService.RuleStore`,
  `BulkPaymentService.PaymentGateway`, `BulkPaymentService.BatchStore`).

## What an agent must not do

- Merge, approve or dismiss reviews; push to `main`; force-push.
- Match an inbound credit on anything less than the full virtual account number, including its check digit. When in
  doubt, a credit goes to suspense.
- Let a sweep take an account below zero, or post sweeps anywhere except through `SweepService.Ledger`.
- Submit a bulk item without its stable idempotency key (`batchId:lineNumber`), or resubmit a batch that was
  already submitted.
- Call payments-hub or core-ledger directly from the domain packages. Integrations live in `adapter.clients`.
- Use `double` or `float` for money, or round without an explicit `RoundingMode`.
- Put real account numbers, routing numbers or company names in code, tests or samples. Use the synthetic ranges in
  the README.
- Modify `.github/workflows`, `CODEOWNERS` or this file unless the issue explicitly asks for it.

## Build and verify

```bash
mvn -B verify                         # unit tests + API tests (stub integrations, no other services needed)
mvn spring-boot:run                   # service on :8083, Swagger UI at /swagger-ui.html
docker build -t cash-management .
```

Set `aurenor.cash.integrations=live` to call core-ledger (`:8081`) and payments-hub (`:8080`) instead of stubs.

## Code map

| Path | Responsibility | Spring? |
|---|---|---|
| `virtualaccount` | VA issuing (Luhn check digit), inbound credit reconciliation, suspense | No |
| `sweep` | `SweepEngine` (pure calculation) and `SweepService` (reads balances, books transfers) | No |
| `bulk` | CSV parsing and validation, batch control totals, submission, client report | No |
| `common` | ABA routing and Luhn checks, `CashException` | No |
| `adapter.memory` | In-memory stores (pilot only, see ADR 0002) | No |
| `adapter.clients` | core-ledger and payments-hub clients, plus stubs | Yes |
| `adapter.web` | REST API and error mapping | Yes |

## Domain conventions

- Virtual account number: `88` + 3-digit client code + 4-digit sequence + Luhn check digit (10 digits).
- Sweeps run after end-of-day close. Concentrations (participant surplus up to the header) are computed before
  funding (header down to participants), so a header can fund deficits from same-day surpluses.
- Bulk file control totals (trailer count and amount) must agree exactly, or the whole file is rejected.
- Everything a client downloads is a CSV that may be opened in a spreadsheet: treat it as untrusted output.
