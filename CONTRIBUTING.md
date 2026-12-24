# Contributing

Humans and AI agents follow the same workflow; agents also follow [AGENTS.md](AGENTS.md).

1. Start from an issue with acceptance criteria.
2. Branch from `main`: `fix/<n>-slug`, `feat/<n>-slug`, or `agent/<n>-slug`.
3. `mvn -B verify` must pass.
4. Fill in the client-money checklist in the PR template.
5. CI, CodeQL and a CODEOWNER approval are required to merge. Squash-merge with a Conventional Commit title.

Requirements: JDK 21, Maven 3.9+, Docker (optional).
