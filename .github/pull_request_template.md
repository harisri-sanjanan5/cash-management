## What and why

<!-- One or two sentences. Link the issue: "Closes #123". -->

Closes #

## Author

- [ ] Human
- [ ] AI agent (name/version):

## Change type

- [ ] Bug fix
- [ ] Feature / story
- [ ] Tests only
- [ ] Refactor (no behaviour change)
- [ ] Dependency / security remediation
- [ ] Documentation

## Client money

- [ ] Inbound credits still match only an exact, valid virtual account; anything uncertain goes to suspense
- [ ] No sweep can take an account below zero
- [ ] No path can submit the same payment twice (idempotency keys, duplicate files, resubmission)
- [ ] Money as `BigDecimal` with explicit scale and rounding; no `double`
- [ ] Client-facing output (CSV reports, error messages) cannot carry executable or injected content

## Checks

- [ ] `mvn verify` passes
- [ ] Only synthetic data in code, tests and samples
