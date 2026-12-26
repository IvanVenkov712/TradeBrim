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

## Testing

- **Do not create or add tests unless explicitly requested by the user.**
- Do not modify existing tests merely to make them pass. Ask before changing their intended behavior.
- Running existing tests and compilation checks is allowed. Report relevant failures and potential gaps.

## Communication

- Report significant design decisions, correctness risks, and unresolved issues.
- Do not silently change business rules or public contracts.
