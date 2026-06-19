# ADR-0006: Event-Driven Internal Architecture

**Status:** Approved

**Context:**
To support a modular monolith that can evolve into microservices, and to handle complex, asynchronous business processes (like diagnosis after delivery), bounded contexts need a decoupled way to communicate.

**Decision:**
Bounded contexts communicate through domain events.

**Use:**
- Domain Events
- Outbox Pattern

**Avoid:**
- Direct coupling (synchronous inter-module calls for state changes).

**Consequences:**
- Workflows are eventual consistent.
- Requires reliable event publishing and processing infrastructure.

**Risks:**
- Eventual consistency can introduce UI/UX challenges (e.g., waiting for an action to reflect).
- Eventual consistency complicates transaction boundaries.

**Enforcement Rules:**
- A module executing a state-changing command must not synchronously invoke a state-changing command in another module.

Allowed:
- Domain events for cross-context state changes
- Published read interfaces for queries
- Read models for UI/API use

Forbidden:
- Calling another module’s command handler directly
- Sharing repositories across modules
- Updating another module’s tables