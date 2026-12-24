# ADR 0001: Framework-free domain with ports

- Status: Accepted
- Date: 2026-09-14

## Context

Cash management sits between clients and two systems of record: core-ledger (balances) and payments-hub (outgoing
payments). The matching, sweep and file rules change often and must be reviewed by treasury operations, who read
tests, not Spring configuration.

## Decision

The `virtualaccount`, `sweep` and `bulk` packages are plain Java with no framework imports. They depend on ports
(`VirtualAccountStore`, `SweepService.Ledger`, `SweepService.RuleStore`, `BulkPaymentService.PaymentGateway`,
`BulkPaymentService.BatchStore`). Spring lives only in `adapter.*` and `config`.

`SweepEngine` is a pure function from rules and balances to transfers, so every sweep scenario is a unit test with no
mocks.

## Consequences

- Rule changes are tested in milliseconds; API tests cover wiring only.
- Replacing in-memory storage (ADR 0002) or the HTTP clients does not touch domain code.
