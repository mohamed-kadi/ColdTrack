# ADR-0011: Event Metadata Standard

**Status:** Approved

**Context:**
For an event-driven system to be observable, traceable, and auditable, every domain event must carry consistent metadata.

**Decision:**
All business-critical events must contain:
- eventId
- eventType
- eventVersion
- tenantId
- actorId
- aggregateId
- correlationId
- causationId
- occurredAt
- recordedAt

Event payload contains the event-specific business data and is not part of the metadata envelope.

No `eventStore` metadata field is required. Event ownership is determined by the owning module, event type, and aggregate type.

**Consequences:**
- The platform infrastructure must provide base classes or interfaces for Domain Events to enforce these fields.
- Tracing tools can easily reconstruct sagas and user journeys.
- Localized outbox tables preserve the metadata envelope while retaining module ownership.

**Risks:**
- Missing metadata will break the audit log and tracing views.

**Enforcement Rules:**
- Domain events persisted to localized outbox tables must preserve the standardized metadata envelope.
- Required metadata fields must be validated before publication. `causationId` may be null only for the root event of a workflow.
- Event publishers must fail to compile or throw runtime errors if required metadata is missing.
