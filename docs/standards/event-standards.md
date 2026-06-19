# Event Standards

This document outlines the rules for creating, publishing, and consuming Domain Events within the ColdTrack system, conforming to ADR-0011 and our event-driven architecture.

## 1. The Transactional Outbox Pattern
- **Direct Publishing is Forbidden:** Application code must never publish events directly to an external message broker or asynchronous event bus.
- **Atomicity:** Events must be persisted to the module's localized `outbox_events` table in the exact same database transaction that updates the aggregate's state.
- **Relay:** A platform-level daemon/scheduler will poll the outbox tables and relay the events to the internal bus (or external broker when introduced later).

## 2. Event Structure and Metadata
Events must adhere to a standardized metadata envelope to ensure traceability and idempotency across the monolith.
Every business-critical event must include:
- **eventId:** A unique UUID for the event.
- **eventType:** The event name (e.g., `DiagnosticRunCompleted`).
- **eventVersion:** Supports schema evolution.
- **tenantId:** The tenant associated with the event.
- **actorId:** The user or system that triggered the event.
- **aggregateId:** The ID of the aggregate root (e.g., Shipment ID).
- **correlationId:** Tracks the whole business workflow.
- **causationId:** Tracks the direct triggering event.
- **occurredAt:** Business time.
- **recordedAt:** System persistence time.
- **payload:** The specific business data. Must not contain AI-generated conclusions.

### Event Lineage Rules
- **correlationId** must remain constant throughout a business workflow.
- **causationId** must reference the eventId that directly caused the current event.
- **causationId may be null only for the root event of a workflow.**
- Root events start a new event chain and establish the initial correlationId.

## 3. Immutability
- Events represent facts that have already happened. They are immutable.
- In Java, events must be implemented using the `record` keyword.

## 4. Payload Design
- **Self-Contained (Preferred):** Include enough information in the event payload for downstream consumers to do their jobs without needing to make synchronous HTTP callbacks to the originating module. This is critical for the `evidence` module to build its immutable packages reliably.
- **Fat vs. Thin:** Favor slightly "fatter" events over "thin" (reference-only) events to minimize cross-module coupling and read latency.

## 5. Consumer Idempotency Rules
- Event consumers must be idempotent.
- Consumers must safely handle duplicate event delivery from the Outbox relay.
- Each consumer should track processed event IDs or use deterministic upserts.
