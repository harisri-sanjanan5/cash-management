# Security policy

`cash-management` is a demonstration service for a fictional bank and holds only synthetic data.

## Reporting a vulnerability

Use **Security → Report a vulnerability** on this repository. Do not open a public issue.

## Controls in this repository

| Control | Where |
|---|---|
| CodeQL (Java) on every PR and weekly | `.github/workflows/codeql.yml` |
| Dependabot version and security updates | `.github/dependabot.yml` |
| Secret scanning and push protection | Repository settings |
| Protected `main`: PR, passing checks, CODEOWNER review | Repository rulesets |
| Credits match only an exact, Luhn-valid virtual account; otherwise suspense | `virtualaccount/VirtualAccountService.java` |
| Bulk file control totals; per-item idempotency keys to payments-hub | `bulk/BulkPaymentService.java` |
| Per-payment amount ceiling | `bulk/BulkFileParser.java` |

## Known limitations (tracked as issues)

- The API has no authentication or client entitlement checks yet; it is intended to run behind the bank's gateway.
- State is held in memory (pilot); a restart loses batches and virtual accounts.
