# Database Design Document

This document defines the physical database schema for the ColdTrack platform using PostgreSQL, mapped strictly from the frozen Event Storming and Domain Design.

## 1. Platform Strategies

### Multi-Tenant Strategy
- **Approach:** Pool-based multi-tenancy (Shared Database, Shared Schema).
- **Implementation:** Every transactional, event, audit, evidence, and read-model table has a mandatory `tenant_id` (UUID) column.
- **Enforcement:** Application-level row-level security (RLS) policies in PostgreSQL will enforce tenant isolation automatically for all queries.

### CorrelationId & CausationId Storage Strategy
- **Approach:** Event & Audit-level storage. 
- **Implementation:** `correlation_id` and `causation_id` are stored directly as indexed UUID columns in the `event_store` and `audit_logs` tables. 
- **Usage:** Used primarily for tracing sagas, building read models, and forensic analysis. They are *not* stored on transactional aggregate tables (e.g., `shipments`, `claims`) to avoid domain pollution, as aggregates represent current state, not process flow.

### IdempotencyKey Storage Strategy
- **Approach:** Dedicated Gateway Table.
- **Implementation:** Stored in the `idempotency_keys` table to decouple deduplication logic from business transactions. Handlers check this table before executing business logic.

---

## 2. Platform Infrastructure & Cross-Cutting Concerns

### 2.1 `event_store` (Event Table)
- **Why it exists:** The immutable append-only log of all domain events. It is the single source of truth for the system's state.
- **Owning Context:** Platform Infrastructure.
- **Read By:** All contexts (for replay, projection, and reactive workflows).
- **Audit Strategy:** N/A (It is inherently an audit log).
- **Retention Strategy:** Permanent. Never delete or modify.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `event_id` | UUID | PK | | Unique identifier for the event. |
| `tenant_id` | UUID | | NOT NULL | Multi-tenant boundary. |
| `aggregate_id` | UUID | | NOT NULL | ID of the aggregate root this event belongs to. |
| `aggregate_type` | VARCHAR | | NOT NULL | E.g., 'Shipment', 'Claim'. |
| `event_type` | VARCHAR | | NOT NULL | E.g., 'ShipmentCommissioned'. |
| `event_version` | INTEGER | | NOT NULL | Schema version of the payload (starts at 1). |
| `aggregate_version`| INTEGER | | NOT NULL | The version of the aggregate *after* this event is applied. |
| `payload` | JSONB | | NOT NULL | The event data. |
| `occurred_at` | TIMESTAMPTZ | | NOT NULL | Business time the event happened. |
| `recorded_at` | TIMESTAMPTZ | | NOT NULL | System time the event was persisted. |
| `correlation_id` | UUID | | NOT NULL | Process flow tracker. |
| `causation_id` | UUID | | | Cause of this event. |
| `actor_id` | UUID | | NOT NULL | ID of the user or system that triggered the event. |

- **Indexes:** 
  - `idx_event_store_tenant_aggregate_version` (UNIQUE: `tenant_id`, `aggregate_id`, `aggregate_version`)
  - `idx_event_store_correlation` (`correlation_id`)
  - `idx_event_store_causation` (`causation_id`)

### 2.2 `audit_logs` (Audit Table)
- **Why it exists:** Immutable ledger of all system actions for forensic compliance. Separated from the event store to allow rich metadata without bloating domain replay.
- **Owning Context:** Platform Audit.
- **Read By:** Compliance/Admin (Read-only).
- **Audit Strategy:** Self-auditing. Immutable.
- **Retention Strategy:** Business-critical audit records are permanent. Operational metadata retention is configurable.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `audit_event_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `event_type` | VARCHAR | | NOT NULL | Maps to Domain Event. |
| `actor_id` | UUID | | NOT NULL | |
| `timestamp` | TIMESTAMPTZ | | NOT NULL | When the audit record was created. |
| `aggregate_id` | UUID | | NOT NULL | |
| `context_name` | VARCHAR | | NOT NULL | E.g., 'Shipment & Custody'. |
| `correlation_id` | UUID | | NOT NULL | |
| `causation_id` | UUID | | | |
| `metadata` | JSONB | | NOT NULL | Raw snapshot of relevant data. |

- **Indexes:**
  - `idx_audit_logs_tenant_aggregate` (`tenant_id`, `aggregate_id`)
  - `idx_audit_logs_correlation` (`correlation_id`)

### 2.3 `idempotency_keys` (Transactional)
- **Why it exists:** Prevents duplicate processing of externally triggered commands.
- **Owning Context:** Platform Infrastructure.
- **Read By:** Command Handlers across all contexts.
- **Audit Strategy:** Logged via command execution success/fail events.
- **Retention Strategy:** 30-day rolling expiration (deleted after `expires_at`).

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `idempotency_key`| VARCHAR | PK | | Client-provided key. |
| `tenant_id` | UUID | PK | | Multi-tenant partition. |
| `command_type` | VARCHAR | | NOT NULL | E.g., 'CommissionShipment'. |
| `status` | VARCHAR | | NOT NULL | 'Processed', 'Failed'. |
| `response_payload`| JSONB | | | Result for safe retries. |
| `created_at` | TIMESTAMPTZ | | NOT NULL | |
| `expires_at` | TIMESTAMPTZ | | NOT NULL | |

- **Constraints:** `CHECK (status IN ('Processed', 'Failed'))`

### 2.4 `outbox_messages` (Transactional / Infrastructure)
- **Why it exists:** Implements the Transactional Outbox pattern to guarantee exactly-once event publishing to message brokers without distributed transactions.
- **Owning Context:** Platform Infrastructure.
- **Read By:** Outbox Relay/Forwarder.
- **Retention Strategy:** Deleted immediately after successful publishing.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `message_id` | UUID | PK | | Unique identifier for the outbox message. |
| `tenant_id` | UUID | | NOT NULL | |
| `event_type` | VARCHAR | | NOT NULL | |
| `payload` | JSONB | | NOT NULL | The event payload to publish. |
| `status` | VARCHAR | | NOT NULL | 'Pending', 'Processing', 'Published', 'Failed'. |
| `attempt_count` | INTEGER | | NOT NULL DEFAULT 0 | Number of publish attempts. |
| `published_at` | TIMESTAMPTZ | | | When it was successfully published. |
| `last_error` | TEXT | | | Error message from the last failed attempt. |
| `created_at` | TIMESTAMPTZ | | NOT NULL | |

---

## 3. Network & Trust Context

### 3.1 `participants` (Transactional)
- **Why it exists:** Maintains the true identity and roles of external actors.
- **Owning Context:** Network & Trust.
- **Read By:** All other contexts (via UUID references).
- **Audit Strategy:** Standard event sourcing for changes (`ParticipantRegistered`, `RoleUpdated`).
- **Retention Strategy:** Soft delete (`is_active = false`) to maintain historical references.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `participant_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `name` | VARCHAR | | NOT NULL | |
| `role` | VARCHAR | | NOT NULL | 'Retailer', 'Supplier', 'Carrier'. |
| `is_active` | BOOLEAN | | NOT NULL DEFAULT true | |
| `version` | INTEGER | | NOT NULL | Optimistic concurrency. |

- **Constraints:** `CHECK (role IN ('Retailer', 'Supplier', 'Carrier'))`
- **Indexes:** `idx_participants_tenant_role` (`tenant_id`, `role`)

### 3.2 `participant_relationships` (Transactional)
- **Why it exists:** Supports Network Hub visibility and trust relationships between participants (e.g., Retailer trusts Supplier).
- **Owning Context:** Network & Trust.
- **Read By:** Identity & Access (for visibility filtering), Contracts.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `relationship_id`| UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `grantor_id` | UUID | FK -> participants | NOT NULL | Participant granting visibility/trust. |
| `grantee_id` | UUID | FK -> participants | NOT NULL | Participant receiving visibility/trust. |
| `relationship_type`| VARCHAR | | NOT NULL | E.g., 'Visibility', 'Delegation'. |
| `created_at` | TIMESTAMPTZ | | NOT NULL | |

- **Indexes:** `idx_participant_rels_grantor_grantee` (UNIQUE: `tenant_id`, `grantor_id`, `grantee_id`, `relationship_type`)

---

## 4. Master Data Context

### 4.1 `products` (Transactional)
- **Why it exists:** Central directory for items being shipped.
- **Owning Context:** Master Data.
- **Read By:** Shipment & Custody, Loss Impact.
- **Audit Strategy:** Tracked via `MasterDataUpdated` events.
- **Retention Strategy:** Soft delete.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `product_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `sku` | VARCHAR | | NOT NULL | |
| `name` | VARCHAR | | NOT NULL | |
| `version` | INTEGER | | NOT NULL | |

- **Indexes:** `idx_products_tenant_sku` (UNIQUE: `tenant_id`, `sku`)

### 4.2 `product_batches` (Transactional)
- **Why it exists:** Tracks specific batches or lots of products for traceability.
- **Owning Context:** Master Data.
- **Read By:** Shipment & Custody.
- **Retention Strategy:** Soft delete.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `batch_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `product_id` | UUID | FK -> products | NOT NULL | |
| `lot_number` | VARCHAR | | NOT NULL | |
| `manufactured_date`| DATE | | | |
| `expiration_date` | DATE | | | |
| `version` | INTEGER | | NOT NULL | |

### 4.3 `locations` (Transactional)
- **Why it exists:** Standardizes origin, destination, and checkpoint definitions.
- **Owning Context:** Master Data.
- **Read By:** Shipment & Custody, Diagnosis.
- **Retention Strategy:** Soft delete.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `location_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `name` | VARCHAR | | NOT NULL | |
| `geo_lat` | NUMERIC | | | |
| `geo_lon` | NUMERIC | | | |
| `version` | INTEGER | | NOT NULL | |

---

## 5. Shipment & Custody Context

### 5.1 `shipments` (Transactional)
- **Why it exists:** Manages the core physical movement and lifecycle state machine.
- **Owning Context:** Shipment & Custody.
- **Read By:** Contracts, Diagnosis, Claims.
- **Audit Strategy:** Fully event sourced.
- **Retention Strategy:** Permanent (active lifecycle).

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `shipment_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `status` | VARCHAR | | NOT NULL | |
| `origin_location_id`| UUID | FK -> locations | NOT NULL | |
| `destination_location_id`| UUID | FK -> locations | NOT NULL | |
| `version` | INTEGER | | NOT NULL | |

- **Constraints:** `CHECK (status IN ('Draft', 'Commissioned', 'InTransit', 'Delivered', 'Accepted', 'Rejected'))`

### 5.2 `shipment_items` (Transactional)
- **Why it exists:** Maps the specific products and quantities that belong to a shipment.
- **Owning Context:** Shipment & Custody.
- **Read By:** Loss Impact.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `item_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `product_id` | UUID | FK -> products | NOT NULL | Soft link. |
| `batch_id` | UUID | FK -> product_batches| | Soft link. |
| `quantity` | INTEGER | | NOT NULL | |

- **Constraints:** `CHECK (quantity > 0)`

### 5.3 `custody_transfers` (Transactional)
- **Why it exists:** Represents the historical log and current state of physical possession.
- **Owning Context:** Shipment & Custody.
- **Read By:** Diagnosis (to determine who held goods during a failure).
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `transfer_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `party_participant_id`| UUID | FK -> participants | NOT NULL | |
| `window_start_time` | TIMESTAMPTZ | | NOT NULL | |
| `window_end_time` | TIMESTAMPTZ | | | Null if active. |

- **Constraints:** `CHECK (window_end_time IS NULL OR window_end_time >= window_start_time)`
- **Indexes:** `idx_custody_transfers_shipment` (`tenant_id`, `shipment_id`)

---

## 6. Contracts & Compliance Context

### 6.1 `shipment_contracts` (Transactional)
- **Why it exists:** Isolates the active, frozen ruleset for a shipment to ensure reproducibility for claims.
- **Owning Context:** Contracts & Compliance.
- **Read By:** Diagnosis.
- **Audit Strategy:** Immutability verified by `ContractSnapshotted` event.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `contract_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | Soft link. |
| `is_frozen` | BOOLEAN | | NOT NULL | |
| `version` | INTEGER | | NOT NULL | |

- **Indexes:** `idx_shipment_contracts_shipment` (UNIQUE: `tenant_id`, `shipment_id`)

### 6.2 `contract_rules` (Transactional)
- **Why it exists:** The individual threshold definitions belonging to a contract.
- **Owning Context:** Contracts & Compliance.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `rule_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `contract_id` | UUID | FK -> shipment_contracts| NOT NULL | |
| `rule_type` | VARCHAR | | NOT NULL | E.g., 'TemperatureThreshold'. |
| `min_value` | NUMERIC | | | |
| `max_value` | NUMERIC | | | |
| `severity` | VARCHAR | | NOT NULL | 'Warning', 'Critical'. |

- **Constraints:** `CHECK (severity IN ('Warning', 'Critical'))`, `CHECK (min_value <= max_value)`

---

## 7. Observations & Inspections Context

### 7.1 `observations` (Event-like, Append-Only)
- **Why it exists:** High-volume storage for raw telemetry data (e.g., IoT temperature readings).
- **Owning Context:** Observations & Inspections.
- **Read By:** Data Quality, Diagnosis.
- **Audit Strategy:** Immutable rows. Modification prohibited.
- **Retention Strategy:** Hot storage for 12 months, cold archive thereafter.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `observation_id`| UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `type` | VARCHAR | | NOT NULL | E.g., 'Temperature'. |
| `payload` | JSONB | | NOT NULL | Reading value. |
| `occurred_at` | TIMESTAMPTZ | | NOT NULL | Sensor time. |
| `recorded_at` | TIMESTAMPTZ | | NOT NULL | Ingestion time. |
| `source` | VARCHAR | | NOT NULL | 'CSV_Import', 'API'. |

- **Indexes:** `idx_observations_shipment_time` (`tenant_id`, `shipment_id`, `occurred_at` DESC)

### 7.2 `inspections` (Transactional)
- **Why it exists:** Formal human QA evaluation results.
- **Owning Context:** Observations & Inspections.
- **Read By:** Diagnosis.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `inspection_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `inspector_id` | UUID | FK -> participants | NOT NULL | |
| `result` | VARCHAR | | NOT NULL | 'Pass', 'Fail', 'Partial'. |
| `occurred_at` | TIMESTAMPTZ | | NOT NULL | |

- **Constraints:** `CHECK (result IN ('Pass', 'Fail', 'Partial'))`

### 7.3 `inspection_attachments` (Transactional)
- **Why it exists:** Stores metadata for photos or documents attached to an inspection.
- **Owning Context:** Observations & Inspections.
- **Read By:** Diagnosis.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `attachment_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `inspection_id` | UUID | FK -> inspections | NOT NULL | |
| `file_url` | TEXT | | NOT NULL | Storage link. |
| `file_type` | VARCHAR | | NOT NULL | E.g., 'image/jpeg'. |
| `uploaded_at` | TIMESTAMPTZ | | NOT NULL | |

---

## 8. Data Quality & Trust Context

### 8.1 `quality_assessments` (Transactional)
- **Why it exists:** Evaluates the reliability of the observation stream (drift, gaps).
- **Owning Context:** Data Quality & Trust.
- **Read By:** Diagnosis (to discount faulty data).
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `assessment_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `confidence_score`| NUMERIC(3,2) | | NOT NULL | 0.00 to 1.00. |
| `evaluated_at` | TIMESTAMPTZ | | NOT NULL | |

- **Constraints:** `CHECK (confidence_score >= 0.0 AND confidence_score <= 1.0)`

---

## 9. Diagnosis Context

### 9.1 `diagnostic_runs` (Transactional)
- **Why it exists:** Tracks the state and metadata of a deterministic evaluation.
- **Owning Context:** Diagnosis.
- **Read By:** Evidence Package Workflow.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `diagnosis_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `status` | VARCHAR | | NOT NULL | 'Pending', 'Executing', 'Completed', 'Failed'. |
| `contract_id` | UUID | | NOT NULL | |
| `contract_version`| INTEGER | | NOT NULL | |
| `executed_at` | TIMESTAMPTZ | | NOT NULL | |

- **Constraints:** `CHECK (status IN ('Pending', 'Executing', 'Completed', 'Failed'))`

### 9.2 `verdicts` & `responsibility_attributions` (Transactional)
- **Why it exists:** The deterministic output assigning fault.
- **Owning Context:** Diagnosis.
- **Read By:** Claims, Evidence.

**Table: `verdicts`**
| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `verdict_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `diagnosis_id` | UUID | FK -> diagnostic_runs| NOT NULL | |
| `is_breach` | BOOLEAN | | NOT NULL | |

**Table: `responsibility_attributions`**
| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `attribution_id`| UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `verdict_id` | UUID | FK -> verdicts | NOT NULL | |
| `party_type` | VARCHAR | | NOT NULL | 'Supplier', 'Carrier', 'Warehouse', 'RetailerInternal', 'Unknown'. |
| `percentage` | NUMERIC(5,2) | | NOT NULL | 0.00 to 100.00. |
| `decision_trace`| JSONB | | NOT NULL | Array of ObservationIds/InspectionIds proving fault. |

- **Constraints:** `CHECK (percentage >= 0 AND percentage <= 100)`, `CHECK (party_type IN ('Supplier', 'Carrier', 'Warehouse', 'RetailerInternal', 'Unknown'))`
- **Business Invariant:** ResponsibilityAttribution percentages for a single `verdict_id` must sum to <= 100.

---

## 10. Loss Impact Context

### 10.1 `loss_estimates` (Transactional)
- **Why it exists:** Quantifies the financial damage required to open a claim.
- **Owning Context:** Loss Impact.
- **Read By:** Claims.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `estimate_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `total_amount` | NUMERIC(12,2) | | NOT NULL | |
| `currency` | VARCHAR(3) | | NOT NULL | |
| `version` | INTEGER | | NOT NULL | |

- **Constraints:** `CHECK (total_amount >= 0)`

---

## 11. Claims Workflow Context

### 11.1 `claims` (Transactional)
- **Why it exists:** Orchestrates the post-diagnosis human resolution process.
- **Owning Context:** Claims Workflow.
- **Read By:** Evidence Workflow.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `claim_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `shipment_id` | UUID | FK -> shipments | NOT NULL | |
| `diagnosis_id` | UUID | FK -> diagnostic_runs| NOT NULL | |
| `estimate_id` | UUID | FK -> loss_estimates| NOT NULL | |
| `status` | VARCHAR | | NOT NULL | 'Open', 'UnderReview', 'Disputed', 'Accepted', 'Closed'. |
| `version` | INTEGER | | NOT NULL | |

- **Constraints:** `CHECK (status IN ('Open', 'UnderReview', 'Disputed', 'Accepted', 'Closed'))`

### 11.2 `claim_responses` (Transactional)
- **Why it exists:** Logs the actions and responses from participants during the claim resolution process.
- **Owning Context:** Claims Workflow.
- **Read By:** Audit.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `response_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `claim_id` | UUID | FK -> claims | NOT NULL | |
| `responder_id` | UUID | FK -> participants | NOT NULL | Soft link. |
| `action` | VARCHAR | | NOT NULL | 'Dispute', 'Accept'. |
| `comments` | TEXT | | | |
| `submitted_at` | TIMESTAMPTZ | | NOT NULL | |

---

## 12. Evidence Context

### 12.1 `evidence_manifests` (Evidence Table)
- **Why it exists:** Cryptographically secure metadata binding an immutable PDF/JSON output to the specific data points that created it. Defensible in audits.
- **Owning Context:** Platform / Shared Space.
- **Read By:** Claims, Audits.
- **Audit Strategy:** Strictly immutable. Hash verified.
- **Retention Strategy:** Permanent.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `manifest_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `claim_id` | UUID | FK -> claims | NOT NULL | |
| `package_version`| INTEGER | | NOT NULL | Starts at 1. |
| `diagnostic_run_id`| UUID | FK -> diagnostic_runs| NOT NULL | |
| `evidence_hash` | VARCHAR | | NOT NULL | SHA-256 hash. |
| `storage_url` | TEXT | | NOT NULL | Immutable blob storage link. |
| `contract_version`| INTEGER | | NOT NULL | |
| `observation_ids`| JSONB | | NOT NULL | Array of UUIDs. |
| `inspection_ids`| JSONB | | NOT NULL | Array of UUIDs. |
| `generated_at` | TIMESTAMPTZ | | NOT NULL | |

- **Indexes:** `idx_evidence_manifest_claim_version` (UNIQUE: `tenant_id`, `claim_id`, `package_version`)

---

## 13. Read Models (Projections)

- **Ownership Clarification:** Projections are owned by their originating bounded context (the context responsible for the primary data being projected). The API layer consumes projections but does not own them.

### 13.1 `rm_shipment_tracker` (Read Model Table)
- **Why it exists:** Serves the frontend Shipment Tracker UI. Denormalizes custody and master data.
- **Owning Context:** Shipment & Custody.
- **Read By:** API Layer (Consumed by Frontend UI).
- **Audit/Retention Strategy:** Can be completely dropped and rebuilt from the `event_store` at any time.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `shipment_id` | UUID | PRIMARY KEY | |
| `tenant_id` | UUID | NOT NULL | |
| `status` | VARCHAR | NOT NULL | |
| `current_custodian_name`| VARCHAR | | Denormalized from participants. |
| `origin_name` | VARCHAR | | Denormalized from locations. |
| `destination_name`| VARCHAR | | Denormalized from locations. |
| `last_updated_at`| TIMESTAMPTZ | NOT NULL | |

### 13.2 `rm_active_claims_dashboard` (Read Model Table)
- **Why it exists:** Serves the Active Claims UI. Denormalizes diagnosis, loss, and evidence data.
- **Owning Context:** Claims Workflow.
- **Read By:** API Layer.

| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `claim_id` | UUID | PRIMARY KEY | |
| `tenant_id` | UUID | NOT NULL | |
| `shipment_id` | UUID | NOT NULL | |
| `status` | VARCHAR | NOT NULL | |
| `total_loss_amount`| NUMERIC | | Denormalized. |
| `primary_fault_party`| VARCHAR | | Denormalized from verdicts. |
| `latest_evidence_url`| TEXT | | Denormalized. |
| `correlation_id` | UUID | NOT NULL | Direct link to process. |
| `last_updated_at`| TIMESTAMPTZ | NOT NULL | |

---

## 14. Identity & Access Context

**Architectural Note: User vs. Participant**
- **User:** A human or system identity that authenticates (e.g., Operations Manager, QA Inspector, Claims Reviewer, System Account).
- **Participant:** A business entity participating in the supply chain (e.g., LabelVie, Supplier ABC, Carrier XYZ).
- **Rules:** Users authenticate. Participants own business responsibilities. Users act on behalf of participants. These two concepts must remain strictly separate.

### 14.1 `tenants` (Transactional)
- **Why it exists:** Root entity for multi-tenancy structure.
- **Owning Context:** Identity & Access.
- **Read By:** All contexts (implicitly via RLS).
- **Retention Strategy:** Soft delete.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `tenant_id` | UUID | PK | | |
| `name` | VARCHAR | | NOT NULL | |
| `status` | VARCHAR | | NOT NULL | 'Active', 'Suspended'. |
| `created_at` | TIMESTAMPTZ | | NOT NULL | |

### 14.2 `users` (Transactional)
- **Why it exists:** Represents human or system operators.
- **Owning Context:** Identity & Access.
- **Retention Strategy:** Soft delete.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `user_id` | UUID | PK | | |
| `email` | VARCHAR | | NOT NULL | UNIQUE constraint. |
| `password_hash`| VARCHAR | | | Nullable for SSO. |
| `is_active` | BOOLEAN | | NOT NULL DEFAULT true | |

### 14.3 `tenant_memberships` (Transactional)
- **Why it exists:** Links users to the tenants they have access to.
- **Owning Context:** Identity & Access.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `membership_id`| UUID | PK | | |
| `tenant_id` | UUID | FK -> tenants | NOT NULL | |
| `user_id` | UUID | FK -> users | NOT NULL | |
| `joined_at` | TIMESTAMPTZ | | NOT NULL | |

### 14.4 `membership_roles` (Transactional)
- **Why it exists:** Assigns roles to a user within a specific tenant membership, supporting many-to-many role assignments.
- **Owning Context:** Identity & Access.
- **Read By:** Authorization layer, Claims workflow, Audit layer.
- **Retention Strategy:** Permanent audit history.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `membership_role_id`| UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `membership_id`| UUID | FK -> tenant_memberships| NOT NULL | |
| `role_id` | UUID | FK -> roles | NOT NULL | |
| `assigned_at` | TIMESTAMPTZ | | NOT NULL | |
| `assigned_by_user_id`| UUID | FK -> users | | |

- **Constraints:** UNIQUE (`membership_id`, `role_id`). Role and Membership must belong to the same tenant.

### 14.5 `user_participants` (Transactional)
- **Why it exists:** Associates authenticated users with business participants for visibility filtering, claims ownership, responsibility workflows, and audit attribution.
- **Owning Context:** Identity & Access.

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `mapping_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `user_id` | UUID | FK -> users | NOT NULL | |
| `participant_id`| UUID | FK -> participants | NOT NULL | |
| `assigned_at` | TIMESTAMPTZ | | NOT NULL | |

- **Constraints:** UNIQUE (`user_id`, `participant_id`).

---

## 15. Role-Based Access Control (RBAC) Context

### 15.1 `roles` (Transactional)
- **Why it exists:** Defines sets of permissions.
- **Owning Context:** Identity & Access (RBAC Subdomain).

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `role_id` | UUID | PK | | |
| `tenant_id` | UUID | | NOT NULL | |
| `name` | VARCHAR | | NOT NULL | E.g., 'Admin', 'Viewer'. |

### 15.2 `permissions` (Transactional)
- **Why it exists:** Atomic system actions mapping to policies.
- **Owning Context:** Identity & Access (RBAC Subdomain).

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `permission_id`| UUID | PK | | |
| `code` | VARCHAR | | NOT NULL | UNIQUE. E.g., 'claims:write'. |
| `description` | VARCHAR | | | |

### 15.3 `role_permissions` (Transactional)
- **Why it exists:** Maps permissions directly to roles.
- **Owning Context:** Identity & Access (RBAC Subdomain).

| Column | Type | PK/FK | Constraints | Description |
| :--- | :--- | :--- | :--- | :--- |
| `tenant_id` | UUID | | NOT NULL | |
| `role_id` | UUID | FK -> roles | NOT NULL | |
| `permission_id`| UUID | FK -> permissions| NOT NULL | |

- **Constraints:** PK is (`role_id`, `permission_id`).

---

## 16. Security & Access Model

The security model strictly separates action-based authorization from data visibility.

**Authorization (RBAC) evaluates:**
`User` → `Tenant Membership` → `Membership Roles` → `Permissions`
*Purpose:* Controls what actions a user can perform (e.g., `claims:write`).

**Visibility evaluates:**
`User` → `Participant` → `Participant Relationships` → `Accessible Data`
*Purpose:* Controls what data records a user can see based on the business entities they represent and the trust relationships of those entities.

**Rule:** RBAC controls actions. Participant relationships control visibility. Keep these concerns separate.

---

## 17. Future Evolution

The following concepts are identified for future phases and are documented here to reserve architectural space without expanding current scope:

### 17.1 `evidence_manifest_items`
- **Anticipated Purpose:** Allow granular tracking of individual pieces of evidence within a manifest, enabling more complex evidence versioning and targeted disputes in claims.

### 17.2 `diagnosis_snapshots`
- **Anticipated Purpose:** Capture the exact state of the world (e.g., read models and aggregate states) at the moment a diagnostic run is executed, enhancing reproducibility of complex distributed verdicts.

