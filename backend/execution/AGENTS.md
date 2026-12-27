# AGENTS.md — Order Execution Service

- Read `README.md` before making architectural or domain-related changes. Respect its service boundaries, MVP rules, and documented limitations.
- Follow existing package structure, naming conventions, coding style, and Spring Boot, JPA, PostgreSQL, and Kafka patterns. Consult current official documentation relevant to the project's dependency versions.
- Keep changes focused. Avoid unnecessary abstractions, dependencies, refactoring, and scope expansion.
- Execute only approved MARKET orders in full using the latest known asset price. Throw `PriceNotFoundException` if no price exists; do not check price staleness in the MVP.
- Preserve event-level idempotency and prevent duplicate trades for the same order, including repeated approvals with different event IDs. Detect conflicting data rather than silently ignoring it.
- Keep successful event registration and local database changes in the same transaction. Roll back on unexpected processing failures.
- Do not implement deferred functionality, including Transactional Outbox or its associated consistency solutions, missing/stale-price policies, partial fills, cancellation, or Limit/Stop orders, unless explicitly requested.
- **Do not create, add, or implement tests unless explicitly requested by the user.** Running existing tests and compilation checks is allowed. Do not change existing test expectations merely to make tests pass.
- **During code reviews, do not report problems or risks already documented in project documentation unless explicitly requested by the user.** Report new, undocumented findings and violations of documented requirements.
- Do not silently change business rules, event contracts, or service responsibilities.
