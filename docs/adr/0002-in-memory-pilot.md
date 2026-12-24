# ADR 0002: In-memory storage for the pilot

- Status: Accepted (to be superseded before general availability)
- Date: 2026-09-14

## Context

The pilot runs with two corporate clients, a few hundred virtual accounts and one bulk file a day. Operations can
re-issue state from client instructions if the service restarts. A database schema would have to be designed before
the data model has settled.

## Decision

Use the in-memory stores in `adapter.memory` for the pilot. Every store sits behind a domain port.

## Consequences

- A restart loses virtual accounts, suspense items, sweep rules and batches. This is unacceptable beyond the pilot.
- Moving to PostgreSQL (with Flyway, as in core-ledger) is tracked as an issue and needs only new adapters.
- Duplicate-file detection, once added, must survive restarts, so it is a driver for leaving the pilot.
