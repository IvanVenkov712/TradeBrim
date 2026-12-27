# AGENTS.md - Order Management Service

## Project context

- Read `README.md` before making architectural or domain-related changes.
- Follow the existing Spring Boot, Spring Data JPA, PostgreSQL, and Kafka architecture.
- The service owns orders and their lifecycle, not resource reservations, trade execution, or portfolio settlement.

## Implementation rules

- Keep changes focused on the requested task. Avoid unnecessary abstractions, refactoring, dependencies, and scope expansion.
- Follow existing package structure, naming conventions, and coding style.
- Use current official documentation relevant to the project's dependency versions.
- Enforce valid order state transitions and protect against concurrent updates.
- Preserve HTTP idempotency based on `(user_id, idempotency_key)` and event idempotency based on `eventId`.
- Treat semantically identical repeated events as safe duplicates. Detect conflicting order data, rejection reasons, or trade identifiers instead of silently ignoring them.
- Record processed events and their resulting database changes within the same transaction. Roll back on unexpected processing failures.
- Do not implement partial fills, cancellation, Limit/Stop orders, or Transactional Outbox unless explicitly requested.

## Testing and verification

- **Do not create or add tests unless explicitly requested by the user.**
- Do not modify existing tests merely to make them pass. Ask before changing their intended behavior.
- In a unit test, assert only behavior directly owned by the component under test. Exercise its public API directly. Stub or mock collaborators at the boundary, and test each collaborator's rules in its own unit tests. Use integration tests for behavior that depends on multiple components working together.
- Run the existing tests relevant to the change. When the user requests tests, cover the changed behavior at the appropriate layer, especially order state transitions, HTTP and event idempotency, conflicting events, concurrent updates, and transaction rollback.
- Use `*Test.java` for regular Surefire tests and keep new tests in that suite independent of external infrastructure. Use `*IT.java` for tests that require heavier infrastructure and run them with Failsafe. Prefer PostgreSQL Testcontainers for database-specific behavior and concurrency.
- Place component tests in the corresponding packages under `src/test/java/com/tradebrim/order`. Place scenarios spanning components in `integration` and shared test helpers, fixtures, and configuration in `support`.
- Use the Maven Wrapper with Java 21. See [Testing](docs/testing.md) for commands, infrastructure requirements, current coverage, and the scenarios owned by this service. Report which checks ran, failures, tests left unrun, and relevant coverage gaps.

## Communication

- Report significant design decisions, correctness risks, and unresolved issues.
- Do not silently change business rules or public contracts.
