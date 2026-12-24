# cash-management

Corporate cash management for **Aurenor Bank, N.A.** (a fictional bank). It gives corporate treasury clients three
services on top of the bank's ledger and payment rails:

| Service | What it does for the client | Talks to |
|---|---|---|
| **Virtual accounts** | Issues a unique account number per payer, so incoming money reconciles itself | core-ledger (master accounts) |
| **Liquidity sweeps** | Moves surpluses up to a header account and funds deficits each night (zero- or target-balance) | core-ledger |
| **Bulk payments** | Accepts a CSV of supplier payments, validates it, submits it and returns a result report | payments-hub |

> All data here is synthetic. Routing numbers use unassigned ABA prefixes (15–19); client names are invented.

## Architecture

```mermaid
flowchart LR
    client[Corporate client<br/>treasury portal / H2H] -->|REST| web[adapter.web]
    web --> va[virtualaccount]
    web --> sw[sweep]
    web --> bk[bulk]
    sw -->|Ledger port| lc[adapter.clients]
    bk -->|PaymentGateway port| lc
    va --> mem[(adapter.memory)]
    sw --> mem
    bk --> mem
    lc -->|balances, journal entries| ledger[core-ledger :8081]
    lc -->|payments, Idempotency-Key| hub[payments-hub :8080]
```

The domain packages are plain Java with no Spring imports. Ports in the domain are implemented by adapters.
Storage is in memory: the service is in pilot with two clients (see [ADR 0002](docs/adr/0002-in-memory-pilot.md)).

## Run it

```bash
mvn spring-boot:run          # :8083, stub integrations, Swagger UI at http://localhost:8083/swagger-ui.html
mvn -B verify                # unit and API tests
```

### Try the API

```bash
# Issue a virtual account for a payer of client CUST-1005 (Ironleaf Robotics)
curl -s -XPOST localhost:8083/api/v1/virtual-accounts -H 'Content-Type: application/json' \
  -d '{"clientId":"CUST-1005","masterAccountNumber":"4001002005","clientReference":"IRL-0042"}'

# Reconcile an inbound credit to it
curl -s -XPOST localhost:8083/api/v1/inbound-credits -H 'Content-Type: application/json' \
  -d '{"id":"IN-1","beneficiaryAccount":"8800500012","amount":1250.00,"currency":"USD","valueDate":"2026-12-21"}'

# Upload, submit and download a bulk payment file
curl -s -XPOST 'localhost:8083/api/v1/bulk-payments?clientId=CUST-1005&debtorAccount=4001002005' \
  -H 'Content-Type: text/csv' --data-binary @samples/bulk-payments-valid.csv
```

| Endpoint | Purpose |
|---|---|
| `POST /api/v1/virtual-accounts`, `GET ?clientId=`, `DELETE /{number}` | Issue, list, close virtual accounts |
| `POST /api/v1/inbound-credits`, `GET /api/v1/suspense` | Reconcile a credit; list unmatched credits |
| `POST /api/v1/sweep-rules`, `GET ?clientId=` | Configure sweeps |
| `POST /api/v1/sweeps/preview`, `POST /api/v1/sweeps/execute` | Dry-run with given balances; run against the ledger |
| `POST /api/v1/bulk-payments`, `GET /{id}`, `POST /{id}/submission`, `GET /{id}/report` | Bulk payment lifecycle |

## Synthetic reference data

| Item | Value |
|---|---|
| Clients | `CUST-1005` Ironleaf Robotics Inc, `CUST-1023` Halverson Grocers LLC |
| Header / participant accounts | `4001002005` (header), `4001002305`, `4001002405`, `4001002505` |
| Aurenor routing number | `152073419` |
| Payee routing numbers | `159300266`, `171000094` (unassigned prefixes) |
| Virtual account range | `88` + client code + sequence + Luhn digit, e.g. `8800500012` |

## Repository conventions

- [AGENTS.md](AGENTS.md): rules for AI coding agents.
- [CONTRIBUTING.md](CONTRIBUTING.md): branch, PR and review workflow.
- [docs/adr](docs/adr): architecture decisions.
- Issues labelled `agent-ready` are scoped for an agent to pick up; a human code owner reviews every PR.
