# Implementation Plan & Architectural Outputs

This document bridges the approved Architecture and Domain Design to concrete implementation roadmaps and blueprints.

Canonical lifecycle and event terminology is defined in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md). Sprint 1 provisional runtime names remain compatibility terms until the tracked lifecycle debt is resolved.

## 1. Event Storming Document (MVP Flow)
The chronological flow of domain events in the system.

**Phase 1: Setup & Initialization**
- `ParticipantRegistered` (Retailer, Supplier, Carrier onboarded)
- `VisibilityGranted` (Retailer allows Carrier to view specific shipment IDs)

**Phase 2: Commissioning**
- `ShipmentCommissioned` (Retailer requests a shipment of Product X, Batch Y)
- `ContractSnapshotted` (Rules frozen: e.g., Temp between 2°C and 8°C)

**Phase 3: Execution & Data Collection**
- `CustodyTransferred` (Supplier -> Carrier -> Retailer)
- `ObservationBatchImported` (CSV upload from Carrier temperature logger)
- `ObservationRecorded` (Parsed records appended to the immutable stream)
- `InspectionCompleted` (Retailer dock team submits QA form)

**Phase 4: Fault & Diagnostics**
- `ShipmentRejected` (Triggered by a failed `InspectionCompleted`)
- `DataQualityAnomalyDetected` (System identifies 45-min gap in CSV logger data)
- `QualityAssessmentCompleted` (Confidence score lowered to 80%)
- `DiagnosticRunCompleted` (Engine matches observations against custody windows)
- `VerdictIssued` (Responsibility attributed. e.g., 70% Carrier, 30% Unknown due to data gap)

**Phase 5: Impact & Resolution**
- `LossImpactCalculated` (Retailer enters 50 damaged units at $10/unit = $500 loss)
- `ClaimOpened` (Claim workflow initialized with Evidence Package PDF)
- `ClaimResponseSubmitted` (Carrier disputes, provides counter-comment)
- `ClaimResolved` (Anchor tenant resolves financial deduction)

---

## 2. Aggregate Boundaries Review
Reviewing transactional consistency boundaries.

- **Shipment vs Custody:** `CustodyTransfer` is part of the `Shipment` aggregate. Custody logic inherently alters the `ShipmentStatus` (e.g., to `InTransit` or `Delivered`). Keeping them in one transactional boundary guarantees we never have custody of a shipment that doesn't exist or is already rejected.
- **Contract Snapshotting:** We do NOT query `MasterData` dynamically during Diagnosis. By snapshotting `ShipmentContract` independently upon Commissioning, we guarantee that changing a product's global SLA does not invalidate historical evidence packages.
- **Observations vs Diagnosis:** `ObservationStream` is an append-only log. The `DiagnosticRun` is its own Aggregate because evaluation takes time, fetches data from multiple contexts (Custody, Contract, Quality), and generates complex nested logic (`DecisionTrace`). It must fail or succeed as a single atomic transaction.

---

## 3. Database Design (PostgreSQL MVP Schema)

### Schema: `network`
- `participants` (id, name, role, created_at)
- `visibility_policies` (id, owner_id, viewer_id, resource_type, resource_id)

### Schema: `shipment`
- `shipments` (id, tenant_id, status, origin_id, destination_id)
- `shipment_line_items` (id, shipment_id, product_id, batch_id, lot_number, quantity)
- `custody_chain` (id, shipment_id, from_party_id, to_party_id, start_time, end_time)

### Schema: `contract`
- `shipment_contracts` (id, shipment_id, version, created_at)
- `contract_rules` (id, contract_id, rule_type, min_threshold, max_threshold, severity)

### Schema: `observations`
- `observation_stream` (id, shipment_id, type, payload JSONB, timestamp, source)
- `inspections` (id, shipment_id, inspector_id, result, created_at)
- `inspection_items` (id, inspection_id, parameter, pass_fail, defect_type)

### Schema: `diagnosis`
- `diagnostic_runs` (id, shipment_id, status, triggered_by_event)
- `verdicts` (id, diagnostic_run_id, outcome, confidence_score)
- `responsibility_attributions` (id, verdict_id, party_id, party_type, percentage)
- `decision_traces` (id, attribution_id, evaluation_ast JSONB, observation_refs JSONB)
- `evidence_packages` (id, diagnosis_id, hash, s3_url)

### Schema: `claims`
- `claims` (id, shipment_id, diagnosis_id, loss_estimate_id, status)
- `claim_responses` (id, claim_id, party_id, response_text, action)

---

## 4. Repository Structure (Modular Monolith)

A clean architecture, domain-centric layout (language-agnostic example):

```text
/coldtrack-platform
├── /cmd
│   └── /server                  # Main application entry point (loads all modules)
├── /internal
│   ├── /platform                # Shared Infra (DB Connections, Logger, EventBus)
│   ├── /modules                 # Bounded Contexts (Isolated Domains)
│   │   ├── /network             # -> Entities, Repos, UseCases for Trust
│   │   ├── /masterdata          # -> Entities, Repos, UseCases for Catalog
│   │   ├── /shipment            # -> Entities, Repos, UseCases for Shipment/Custody
│   │   ├── /contracts           # -> Entities, Repos, UseCases for Snapshots
│   │   ├── /observations        # -> Entities, Repos, UseCases for CSV/Inspections
│   │   ├── /quality             # -> Entities, Repos, UseCases for Trust Scoring
│   │   ├── /diagnosis           # -> Entities, Repos, UseCases for Engine/Verdict
│   │   ├── /loss                # -> Entities, Repos, UseCases for Financials
│   │   └── /claims              # -> Entities, Repos, UseCases for Workflow
```

---

## 5. API Contracts (REST API MVP)

**Network & Auth**
- `POST /api/v1/network/participants` - Register a party.

**Shipments**
- `POST /api/v1/shipments` - Commission a new shipment (triggers Contract Snapshot).
- `POST /api/v1/shipments/{id}/custody` - Append a custody transfer window.
- `POST /api/v1/shipments/{id}/status` - Mark Delivered, Accepted, or Rejected.

**Observations & Inspections**
- `POST /api/v1/shipments/{id}/observations/csv` - Upload logger data.
- `POST /api/v1/shipments/{id}/inspections` - Submit QA inspection form.

**Intelligence & Claims**
- `POST /api/v1/shipments/{id}/diagnose` - Manually trigger engine (usually event-driven).
- `GET /api/v1/shipments/{id}/diagnosis` - Fetch the Verdict, Trace, and Attributions.
- `POST /api/v1/shipments/{id}/loss-estimate` - Submit damage calculation.
- `GET /api/v1/claims` - List active claims.
- `POST /api/v1/claims/{id}/response` - Submit a dispute/acceptance from a participant.
- `GET /api/v1/evidence/{hash}` - Public (read-only) download of the Evidence PDF.

---

## 6. Implementation Roadmap

### Phase 1.1: Core Infrastructure
- Initialize repository, Docker-compose (PostgreSQL).
- Setup clean architecture folders (`platform`, `modules`).
- Implement in-memory Event Bus for domain events.
- Implement `Network & Trust Context` (Participants).

### Phase 1.2: The Shipment Backbone
- Implement `Master Data` (Products, Batches, Locations).
- Implement `Shipment Context` (Commissioning, Status Machine).
- Implement `Custody Transfer` logic.
- Implement `Contracts Context` (Snapshotting SLAs on `ShipmentCommissioned`).

### Phase 1.3: Data Ingestion
- Implement `Observations Context` (CSV parsing, immutable storage).
- Implement `Inspection` endpoints.
- Implement `Data Quality Context` (Basic gap detection).

### Phase 1.4: The Intelligence Engine (Critical Path)
- Implement `Diagnosis Context` (AST execution against Contract + Custody + Observations).
- Implement `Responsibility Attribution` (Ensuring unknown fault defaults to `<100%`).
- Implement `Loss Impact Context` (Manual calculation endpoint).

### Phase 1.5: Workflow & Evidence
- Implement `Claims Workflow Context`.
- Implement `Evidence Package` generation (Compile JSON -> Hash -> generate PDF).
- Finalize Anchor Tenant MVP UI/Integration testing.
