# ADR-0012: Transactional Outbox Pattern

**Status:** Approved

**Context:**
If a business transaction commits but the subsequent event publish fails (or vice versa), the system enters an inconsistent state. Distributed transactions (2PC) are too slow and complex.

**Decision:**
All published events must pass through the Outbox.

No direct event publishing from business transactions.

**Consequences:**
- Events are saved to `outbox_messages` in the same database transaction that updates the business entities.
- A separate background relay/worker reads the outbox and publishes the events to the message broker.
- Guarantees at-least-once delivery.

**Risks:**
- Consumers must be idempotent because the outbox relay might publish the same message multiple times in edge cases.

**Enforcement Rules:**
- Repositories/Unit of Work must handle persisting to the outbox. Business logic must not interact with external message buses directly.
- All event consumers must be idempotent.
- Outbox messages must include correlation_id and causation_id.
- Business logic must not publish directly to external message brokers.
- Event publication must happen only through the outbox relay.