# ADR 0003: Concentrate before funding

- Status: Accepted
- Date: 2026-10-02

## Context

A client's sweep structure has one header account and several participants. At end of day some participants have a
surplus and some a deficit.

## Decision

`SweepEngine` computes all CONCENTRATE transfers (participant to header) first, then all FUND transfers (header to
participant). Funding uses the header's balance after concentrations, so same-day surpluses can cover same-day
deficits without an intraday overdraft.

## Consequences

- Transfers are booked in that order, each as its own balanced journal entry with reference
  `sweep:<date>:<ruleId>:<direction>`, so a rerun of the same business date is idempotent in core-ledger.
- Funding must never exceed what the header holds after concentrations. Where it cannot fund in full, the
  shortfall must be reported to operations rather than creating an overdraft.
