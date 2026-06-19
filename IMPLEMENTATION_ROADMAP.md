# MVP Implementation Roadmap

This document outlines the implementation roadmap for the ColdTrack MVP. The implementation is divided into four vertical slices (sprints), ensuring a usable system at the end of each iteration. The roadmap prioritizes business validation over technical completeness while strictly adhering to the approved architecture, domain design, and technical stack (Java 17, Spring Boot 3, PostgreSQL, Modular Monolith).

Canonical lifecycle and event terminology is defined in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md). Accepted deferrals are tracked in [`TECHNICAL_DEBT_REGISTER.md`](TECHNICAL_DEBT_REGISTER.md).

**Technical Constraints Applied:**
- No Kafka/RabbitMQ (using Spring `@Scheduled` for Outbox relay and Spring `ApplicationEventPublisher` for internal in-memory event bus).
- No AI, predictive analytics, or route optimization.
- Strict enforcement of boundaries via ArchUnit and Testcontainers for infrastructure tests.

---

## Sprint 1: Core Custody Tracking & Foundation

**Status:** Accepted on 2026-05-31. The event names in this Sprint 1 section describe the accepted provisional runtime implementation. New modules must use the canonical terminology and compatibility rules in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md).

**1. Goal:** Establish the platform foundation, enable user access, onboard network participants, and track the end-to-end custody lifecycle of a shipment.
**2. Business Value:** Proves the core aggregate works. Users can see who has physical custody of a shipment at any given time without relying on environmental data yet.
**3. Modules Involved:** `platforminfrastructure`, `shared`, `identityaccess`, `networktrust`, `shipmentcustody`.
**4. Database Tables Involved:** `schema_migrations`, `outbox_events`, `users`, `hubs`, `participants`, `shipments`, `custody_transfers`.
**5. Events Involved:** `ParticipantOnboarded`, `ShipmentCreated`, `CustodyTransferred`, `ShipmentCompleted`.
**6. APIs:**
   - `POST /api/auth/login`
   - `POST /api/participants`
   - `POST /api/shipments`
   - `POST /api/shipments/{id}/custody-transfers`
   - `POST /api/shipments/{id}/complete`
   - `GET /api/shipments`
   - `GET /api/shipments/{id}`
**7. UI Screens:** Login, Shipment List, Shipment Creation, Custody Timeline viewer.
**8. Acceptance Criteria:**
   - System builds cleanly with ArchUnit tests passing.
   - User can log in.
   - User can create a shipment assigning a starting participant.
   - Custody can be transferred between participants.
   - A shipment can be marked as completed.
   - The UI correctly displays the chronological custody timeline.
**9. Testing Strategy:**
   - **Architecture:** ArchUnit tests verify no `shipmentcustody` domain classes import Spring or JPA.
   - **Integration:** Testcontainers with PostgreSQL verify Flyway migrations run and repositories save aggregates and outbox events in a single transaction.
**10. Demo Scenario:** "As a Hub Manager, I log in, create a shipment destined for a retailer, and log the handoff to a logistics provider. I view the timeline showing the carrier is currently responsible."
**11. Success Metrics:**
   - Shipment created successfully.
   - Custody transferred successfully.
   - Timeline reconstructed accurately.

---

## Sprint 2: Data Ingestion & Trust Scoring

**1. Goal:** Allow the system to ingest environmental observation data (via CSV) for active shipments and apply deterministic quality scoring to filter out noise.
**2. Business Value:** Validates the ability to process physical sensor data independently of the IoT hardware (simulated via CSV). Ensures only trustworthy data proceeds to the diagnosis engine.
**3. Modules Involved:** `observationsinspections`, `dataqualitytrust`.
**4. Database Tables Involved:** `observation_import_batches`, `observation_import_rows`, `observations`, `quality_assessments`, `quality_anomalies`, localized `outbox_events`, processed-event idempotency records.
**5. Events Involved:** `ObservationRecorded`, `ObservationBatchImported`, `DataQualityAnomalyDetected`, `QualityAssessmentCompleted`.
**6. APIs:**
   - `POST /api/shipments/{id}/observations/import` (multipart/form-data CSV)
   - `GET /api/shipments/{id}/observations`
   - `GET /api/shipments/{id}/data-quality`
**7. UI Screens:** CSV observation import modal (on Shipment Detail).
**8. Acceptance Criteria:**
   - User can upload a CSV containing timestamps and temperatures linked to a specific shipment.
   - The `observationsinspections` module preserves raw import rows and appends immutable normalized observations.
   - The system automatically triggers the `dataqualitytrust` module via event to score the data (e.g., rejecting timestamps from the future).
   - The quality assessment classifies evidence without mutating raw or normalized observations.
**9. Testing Strategy:**
   - **Unit:** Extensive unit tests on the Data Quality domain logic (ValidationRule execution) using pure Java.
   - **E2E:** Uploading a CSV with intentionally bad data verifies that `QualityAssessmentCompleted` correctly identifies failures without mutating the immutable observation stream.
**10. Demo Scenario:** "As a Quality Inspector, I upload a CSV file downloaded from a logger. The system accepts it but flags three readings as invalid due to missing timestamps, scoring the overall batch as 95% reliable."
**11. Success Metrics:**
   - CSV imported successfully.
   - Data quality assessed deterministically.

---

## Sprint 3: Deterministic Diagnosis & SLAs

**1. Goal:** Implement rule-based evaluation of validated data against predefined contracts to automatically detect anomalies and assign responsibility (Verdicts).
**2. Business Value:** The core value proposition of ColdTrack. Replaces manual human auditing with instantaneous, deterministic assignment of fault based on immutable rules.
**3. Modules Involved:** `masterdata`, `contractscompliance`, `diagnosis`.
**4. Database Tables Involved:** `products`, `contracts`, `slas`, `diagnoses`, `anomalies`, `verdicts`.
**5. Events Involved:** `ShipmentRejected`, `QualityAssessmentCompleted`, `ContractSnapshotted`, `DiagnosticRunCompleted`, `VerdictIssued`.
**6. APIs:**
   - `POST /api/contracts`
   - `GET /api/shipments/{id}/diagnosis`
**7. UI Screens:** Diagnosis result viewer (visualizing the verdict and the specific SLA rule breached), Basic Inspection Form.
**8. Acceptance Criteria:**
   - An SLA can be defined (e.g., "Must remain below 4°C").
   - Upon `ShipmentRejected`, the `diagnosis` module consumes `QualityAssessmentCompleted` data and evaluates it against the snapshotted SLA.
   - If an anomaly is found, the system queries the `ShipmentQueryContract` (via Shared Kernel) to determine who had custody at the exact timestamp of the anomaly.
   - A `VerdictIssued` event is published attributing responsibility.
**9. Testing Strategy:**
   - **Unit:** Domain-heavy testing of the `RuleEvaluation` logic. Ensure edge cases (temperature exactly on the threshold) behave deterministically.
   - **Integration:** Verify the Outbox relay successfully passes `ShipmentRejected` to the `diagnosis` event listener to trigger the run.
**10. Demo Scenario:** "The shipment we tracked in Sprint 1 is delivered and rejected after inspection. The CSV data from Sprint 2 shows a temperature spike at 2:00 PM. The system instantly displays a Diagnosis Result: 'Anomaly Detected. Fault assigned to Logistics Provider X based on Custody Timeline match.'"
**11. Success Metrics:**
   - Diagnosis completed automatically.
   - Verdict issued correctly assigning responsibility.

---

## Sprint 4: Financial Resolution & Immutable Evidence

**1. Goal:** Translate physical anomalies into financial impact, orchestrate the claim workflow, and generate an irrefutable evidence package.
**2. Business Value:** Closes the loop. Provides the hub with the automated documentation needed to legally enforce the SLA and recover financial loss without human intervention.
**3. Modules Involved:** `lossimpact`, `claimsworkflow`, `evidence`.
**4. Database Tables Involved:** `loss_impacts`, `claims`, `claim_history`, `evidence_packages`.
**5. Events Involved:** `LossImpactCalculated`, `ClaimOpened`, `ClaimResolved`, `EvidencePackageGenerated`.
**6. APIs:**
   - `POST /api/verdicts/{id}/loss-impact`
   - `GET /api/claims`
   - `GET /api/claims/{id}`
   - `GET /api/evidence/{id}/download` (PDF/JSON generation)
**7. UI Screens:** Loss impact form, Claim detail view, Evidence package viewer/downloader.
**8. Acceptance Criteria:**
   - User can input the financial value of the ruined product via the Loss Impact form.
   - The `claimsworkflow` automatically opens a claim assigned to the responsible party identified in the `Verdict`.
   - The `evidence` module automatically compiles a package containing the SLA, the trusted observations, the custody log, and the verdict.
   - The package is accessible as a single downloadable unit.
**9. Testing Strategy:**
   - **Cross-Module Integration:** Ensure the `evidence` module correctly consumes events from `claimsworkflow`, `diagnosis`, and `lossimpact` to build its read-only projection without performing direct database queries.
**10. Demo Scenario:** "Based on the Verdict from Sprint 3, the manager enters a $5,000 loss. A claim is automatically generated against Provider X. The manager clicks 'Download Evidence' and receives a complete audit trail proving the provider's liability, ready for arbitration."
**11. Success Metrics:**
   - Claim generated successfully.
   - Evidence package generated and immutable.

---

## Recommended Module Implementation Order

To minimize blocked work and respect dependency rules, the development team should implement the modules in the following order:

1. **`platforminfrastructure` & `shared`**
   - *Why:* Foundation. Needs to exist before any module can publish an event (Outbox), define a domain event (Shared Kernel), or query another module (Contracts).
2. **`identityaccess`**
   - *Why:* All API endpoints will require a JWT. Implementing this first avoids needing to bypass security during development.
3. **`networktrust` & `masterdata`**
   - *Why:* These are upstream prerequisites. A shipment cannot be created without Participants (`networktrust`) and Products (`masterdata`).
4. **`shipmentcustody`**
   - *Why:* This is the core aggregate of the application. Everything else revolves around the shipment lifecycle.
5. **`observationsinspections` & `dataqualitytrust`**
   - *Why:* Data ingestion depends on shipments existing. Quality scoring strictly depends on observations existing.
6. **`contractscompliance`**
   - *Why:* SLAs must be defined before they can be evaluated.
7. **`diagnosis`**
   - *Why:* The most complex module. It requires Shipments (for custody mapping), Contracts (for rules), and Data Quality (for trusted readings) to all be fully operational.
8. **`lossimpact` & `claimsworkflow`**
   - *Why:* These represent the workflow reactions to a deterministic failure. They cannot function without a Verdict from the `diagnosis` module.
9. **`evidence`**
   - *Why:* At the very end of the line. It acts purely as a localized read-model aggregator of the events generated by almost all preceding modules. It must be built last once the upstream event structures are stable.
