# Technical Debt Register

## Purpose

This register records architecture and domain work explicitly deferred when Sprint 1 was accepted. A deferred item is not rejected scope: it remains mandatory before the listed release gate.

## Sprint 1 Acceptance

- **Status:** Accepted
- **Accepted Scope:** JWT login, participant onboarding, shipment creation, custody handoff, shipment completion, custody timeline UI, transactional outbox relay, PostgreSQL Testcontainers verification.
- **Acceptance Date:** 2026-05-31
- **Naming Resolution:** Canonical terminology for Sprint 2 onward is defined in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md).

## Register

| ID | Debt Item | Status | Priority | Required Resolution Gate |
| :--- | :--- | :--- | :--- | :--- |
| TD-001 | Deferred RBAC | Deferred - accepted in Sprint 1 | High | Before any external pilot or multi-user production deployment |
| TD-002 | Deferred participant visibility | Deferred - accepted in Sprint 1 | Critical | Before any external pilot or cross-participant data access |
| TD-003 | Deferred immutable custody ledger | Deferred - accepted in Sprint 1 | Critical | Before Sprint 3 diagnosis uses custody as evidence |
| TD-004 | Deferred full shipment lifecycle | Deferred - accepted in Sprint 1 | High | Before Sprint 3 diagnosis and contract-triggered workflows |
| TD-005 | Deferred shipment items | Deferred - accepted in Sprint 1 | High | Before contract snapshots and product-level diagnosis |
| TD-006 | Deferred contract snapshots | Deferred - accepted in Sprint 1 | Critical | Before Sprint 3 diagnosis |

## Debt Details

### TD-001: Deferred RBAC

- **Current State:** Authentication verifies a JWT and tenant ID. Authenticated users do not have membership, role, or permission checks.
- **Required State:** Implement `User -> Membership -> Role -> Permission` authorization independently from participant visibility.
- **References:** ADR-0010 and `DATABASE_DESIGN.md` sections 14 and 15.
- **Risk Until Resolved:** Every authenticated user has the same API capabilities inside a tenant.
- **Exit Criteria:** Membership, role, permission, and endpoint-guard tests exist; privileged operations reject users without explicit permission.

### TD-002: Deferred Participant Visibility

- **Current State:** Shipment and participant reads are filtered by `tenant_id` only.
- **Required State:** Implement `User -> Participant -> Relationships -> Data` visibility with explicit relationship grants and data-layer filtering.
- **References:** ADR-0008, ADR-0010, and `ARCHITECTURE.md` section 12.
- **Risk Until Resolved:** Tenant-level access is too broad for a multi-party supply chain.
- **Exit Criteria:** Relationship tables, user-participant mappings, visibility policies, PostgreSQL RLS or equivalent universal filters, and negative leakage tests exist.

### TD-003: Deferred Immutable Custody Ledger

- **Current State:** Custody windows are persisted and updated as the shipment timeline changes. Outbox events provide traceability but are not an immutable custody source of truth.
- **Required State:** Persist custody facts in an append-only ledger or event store. Record transfer confirmation or deterministic physical evidence.
- **References:** `ARCHITECTURE.md` sections 16 and 17, `DOMAIN_DESIGN.md` custody lifecycle, and ADR-0011.
- **Risk Until Resolved:** Custody evidence is insufficient for defensible diagnosis or evidence packages.
- **Exit Criteria:** Historical custody facts cannot be updated or deleted, transfer evidence is stored, and replay reconstructs the custody chain deterministically.

### TD-004: Deferred Full Shipment Lifecycle

- **Current State:** Sprint 1 implements the provisional `IN_TRANSIT -> COMPLETED` path with coarse-grained `ShipmentCreated` and `ShipmentCompleted` events.
- **Required State:** Implement `Draft -> Commissioned -> InTransit -> Delivered -> Accepted | Rejected` with the canonical events defined in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md).
- **Risk Until Resolved:** Diagnosis and contracts cannot rely on precise lifecycle transitions.
- **Exit Criteria:** State transition invariants, canonical events, compatibility handling for Sprint 1 records, and migration tests exist.

### TD-005: Deferred Shipment Items

- **Current State:** A shipment records origin, destination, and custody, but no products, batches, lots, or quantities.
- **Required State:** Add shipment line items linked to master data identifiers.
- **References:** `DOMAIN_DESIGN.md` Shipment & Custody context and `DATABASE_DESIGN.md` section 5.2.
- **Risk Until Resolved:** Product-level SLA evaluation and financial impact calculations cannot be reproduced.
- **Exit Criteria:** Shipment items are persisted, validated, exposed through shipment queries, and covered by aggregate tests.

### TD-006: Deferred Contract Snapshots

- **Current State:** Shipment creation does not snapshot SLA rules.
- **Required State:** On `ShipmentCommissioned`, create an immutable `ShipmentContract` snapshot with versioned rules.
- **References:** `DOMAIN_DESIGN.md` Contracts & Compliance context and `EVENT_STORMING.md` shipment commissioning workflow.
- **Risk Until Resolved:** Diagnosis could evaluate historical shipments against rules that changed later.
- **Exit Criteria:** Snapshots are immutable, versioned, queryable by shipment ID, and included in deterministic diagnosis tests.

## Sequencing

Sprint 2 may proceed while these items remain deferred because it only appends observations and calculates quality assessments for existing shipments.

Before Sprint 3 begins:

1. Resolve TD-003 immutable custody ledger.
2. Resolve TD-004 full shipment lifecycle.
3. Resolve TD-005 shipment items.
4. Resolve TD-006 contract snapshots.

Before any external pilot:

1. Resolve TD-001 RBAC.
2. Resolve TD-002 participant visibility.

