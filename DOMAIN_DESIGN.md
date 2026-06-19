# Domain Design Document (MVP Phase 1)

This document strictly defines the concrete domain models for the MVP scope of the ColdTrack Supply Chain Claims Intelligence platform.

---

## 1. Network & Trust Context (MVP)
*Manages participants and visibility.*

- **Aggregate Root:** `NetworkHub` (Represents the Anchor Tenant's ecosystem).
- **Entities:** `Participant`.
- **Value Objects:** `ParticipantId`, `ParticipantRole` (Retailer, Supplier, Carrier), `VisibilityPolicy`.
- **Invariants:**
  - A Participant cannot have an empty name or an invalid role.
- **Commands:** `RegisterParticipant`, `GrantVisibility`.
- **Domain Events:** `ParticipantRegistered`, `VisibilityGranted`.
- **Read Models:** `ParticipantDirectory`.
- **Ownership:** Owns the true identity of external actors.

## 2. Shipment & Custody Context (MVP)
*Manages the state machine of movement and legal possession.*

- **Aggregate Root:** `Shipment`.
- **Entities:** `CustodyTransfer`, `ShipmentLeg`, `ShipmentLineItem`.
- **Value Objects:** `ShipmentId`, `ShipmentStatus` (Draft, Commissioned, InTransit, Delivered, Accepted, Rejected), `CustodyWindow` (StartTime, EndTime), `LocationId`, `BatchId`, `LotNumber`.
- **Invariants:**
  - A Shipment cannot be `InTransit` without an active `CustodyTransfer` holding an open `CustodyWindow`.
  - A Shipment cannot be `Accepted` or `Rejected` unless it is `Delivered`.
  - Overlapping `CustodyWindows` are strictly forbidden.
- **Commands:** `CommissionShipment`, `InitiateCustodyTransfer`, `CompleteCustodyTransfer`, `DeliverShipment`, `AcceptShipment`, `RejectShipment`.
- **Domain Events:** `ShipmentCommissioned`, `CustodyTransferred`, `ShipmentDelivered`, `ShipmentRejected`, `ShipmentAccepted`.
- **Read Models:** `ShipmentTrackerView` (Current location and status), `CustodyChainView` (Historical list of who held the goods).
- **Ownership:** Owns the physical progression and legal possession state.

## 3. Contracts & Compliance Context (MVP)
*Manages the frozen rules for a specific shipment.*

- **Aggregate Root:** `ShipmentContract`.
- **Entities:** `Rule`.
- **Value Objects:** `ContractId`, `Threshold` (e.g., MinTemp, MaxTemp, MaxTransitDuration), `RuleSeverity` (Warning, Critical).
- **Invariants:**
  - A `ShipmentContract` becomes immutable the moment it is attached to a `ShipmentCommissioned` event.
  - Threshold boundaries must be logically valid (MinTemp cannot be > MaxTemp).
- **Commands:** `SnapshotContractForShipment`.
- **Domain Events:** `ContractSnapshotted`.
- **Read Models:** `ActiveContractView`.
- **Ownership:** Owns the exact SLAs active for a specific shipment ID.

## 4. Observations & Inspections Context (MVP)
*Manages manual/CSV facts and formal human QA evaluations.*

- **Aggregate Roots:** `ObservationStream` (Bound to a `ShipmentId`), `InspectionRecord`.
- **Entities:** `Observation`, `InspectionItem`.
- **Value Objects:** `ObservationId`, `ObservationType` (Temperature, Signature), `ObservationPayload`, `Timestamp`, `Source` (Manual_Entry, CSV_Import), `InspectionId`, `InspectionResult` (Pass, Fail, Partial), `DefectType`.
- **Invariants:**
  - An `Observation` must have a valid UTC `Timestamp`.
  - Once recorded, an `Observation` is append-only and strictly immutable.
  - An `InspectionRecord` must be explicitly linked to a `CustodyWindow` or `Shipment` state (e.g., Receipt).
- **Commands:** `AppendObservation`, `ImportCsvObservations`, `SubmitInspectionRecord`.
- **Domain Events:** `ObservationRecorded`, `ObservationBatchImported`, `InspectionCompleted`, `InspectionFailed`.
- **Read Models:** `ShipmentObservationTimeline`, `InspectionSummary`.
- **Ownership:** Owns raw telemetry facts and formal structured human QA evaluations.

## 5. Data Quality & Trust Context (MVP)
*Evaluates the reliability of the Observation stream.*

- **Aggregate Root:** `QualityAssessment` (Bound to a `ShipmentId`).
- **Entities:** `Anomaly`.
- **Value Objects:** `ConfidenceScore` (0.0 - 1.0), `AnomalyType` (MissingDataGap, FutureTimestamp, UnorderedSequence).
- **Invariants:**
  - A `ConfidenceScore` must be calculated deterministically based on predefined gap tolerances.
- **Commands:** `EvaluateObservationStream`.
- **Domain Events:** `QualityAssessmentCompleted`, `DataQualityAnomalyDetected`.
- **Read Models:** `ShipmentDataQualityReport`.
- **Ownership:** Owns the meta-data about the reliability of the facts.

## 6. Diagnosis Context (MVP)
*The deterministic execution engine.*

- **Aggregate Root:** `DiagnosticRun`.
- **Entities:** `Verdict`, `ResponsibilityAttribution`, `DecisionTrace`.
- **Value Objects:** `DiagnosisId`, `DiagnosticStatus` (Pending, Executing, Completed, Failed), `PartyType` (Supplier, Carrier, Warehouse, RetailerInternal, Unknown), `Percentage` (0-100).
- **Invariants:**
  - A `DiagnosticRun` cannot execute without a linked `ShipmentContract` and a finalized `CustodyChain`.
  - Known responsibility percentages may sum to less than 100%. The remaining percentage MUST be attributed to the `Unknown` party type.
  - The system must NEVER invent responsibility without explicit evidence. Every `ResponsibilityAttribution` (except `Unknown`) MUST have at least one `ObservationId` or `InspectionId` referenced in its `DecisionTrace`.
- **Commands:** `ExecuteDiagnosticRun`.
- **Domain Events:** `DiagnosticRunCompleted`, `VerdictIssued`.
- **Read Models:** `DiagnosticSummaryView`.
- **Ownership:** Owns the deterministic synthesis of facts, rules, and custody.

## 7. Loss Impact Context (MVP)
*Estimates financial damage.*

- **Aggregate Root:** `LossEstimate`.
- **Entities:** `CostComponent`.
- **Value Objects:** `EstimateId`, `MonetaryValue` (Amount, Currency), `CostCategory` (DirectGoodsValue, OperationalCost).
- **Invariants:**
  - `MonetaryValue` cannot be negative.
- **Commands:** `CalculateLossImpact` (Input: product value, damaged quantity).
- **Domain Events:** `LossImpactCalculated`.
- **Read Models:** `FinancialImpactSummary`.
- **Ownership:** Owns the financial quantification of a rejection.

## 8. Claims Workflow Context (MVP)
*Manages human resolution.*

- **Aggregate Root:** `Claim`.
- **Entities:** `ClaimResponse`.
- **Value Objects:** `ClaimId`, `ClaimStatus` (Open, UnderReview, Disputed, Accepted, Closed), `ResolutionOutcome`.
- **Invariants:**
  - A `Claim` must be initialized with a valid `DiagnosisId` and `LossEstimateId`.
  - A `Claim` cannot transition from `Open` directly to `Closed` without passing through `Accepted` or `Disputed`.
- **Commands:** `OpenClaim`, `SubmitResponse`, `AcceptClaim`, `DisputeClaim`, `CloseClaim`.
- **Domain Events:** `ClaimOpened`, `ClaimStatusChanged`, `ClaimResponseSubmitted`.
- **Read Models:** `ActiveClaimsDashboard`.
- **Ownership:** Owns the post-diagnostic business process.

## 9. Master Data Context (MVP)
*Reference definitions.*

- **Aggregate Root:** `ProductCatalog`, `LocationDirectory`.
- **Entities:** `Product`, `ProductBatch`, `Location`.
- **Value Objects:** `SKU`, `LotNumber`, `GeoCoordinate`.
- **Ownership:** Standard reference data.

---

## Lifecycles

### Shipment Lifecycle
1. **Draft:** Created by Retailer, defining expected products, batches/lots, and participants.
2. **Commissioned:** The `ShipmentContract` is snapshotted. It is now immutable.
3. **InTransit:** The first `CustodyTransfer` is initiated (e.g., goods leave Supplier).
4. **Delivered:** Goods arrive at Retailer dock. `CustodyWindow` for the final carrier closes.
5. **Accepted / Rejected:** QA inspection is performed. If `Rejected`, the state machine halts and triggers the Diagnosis lifecycle.

### Custody Transfer Lifecycle
1. **Initiated:** Party A signals intent to hand over to Party B.
2. **Completed:** Party B confirms receipt (in MVP, recorded via manual entry by Anchor Tenant). An immutable `CustodyWindow` is appended to the `CustodyChain`.

### Diagnosis Lifecycle
1. **Triggered:** A `ShipmentRejected` event occurs.
2. **Data Assembly:** The engine gathers the `ShipmentContract`, `ObservationStream`, `InspectionRecords`, `CustodyChain`, and `QualityAssessment`.
3. **Evaluation:** The deterministic engine iterates over the `CustodyChain`, checking `Observations` and `Inspections` within those time windows against the `ShipmentContract`.
4. **Verdict Generation:** The engine outputs a `Verdict` with `DecisionTraces`.
5. **Attribution:** The engine assigns percentages via `ResponsibilityAttribution` (with unproven fault assigned to `Unknown`).
6. **Completed:** The `VerdictIssued` event is fired.

### Loss Impact Lifecycle (MVP Manual)
1. **Triggered:** Post-Diagnosis or manually via Retailer.
2. **Calculation:** User inputs damaged quantity and unit cost.
3. **Persisted:** A `LossEstimate` is generated and attached to the Shipment.

### Claim Lifecycle
1. **Open:** Triggered by a completed Diagnosis + Loss Estimate.
2. **Under Review:** Assigned party (e.g., Carrier) opens the generated Evidence PDF.
3. **Accepted / Disputed:** The party logs their response.
4. **Closed:** Anchor tenant finalizes the financial deduction/resolution.

### Evidence Package Lifecycle
1. **Assembly:** Triggered by `VerdictIssued` and `LossImpactCalculated`.
2. **Compilation:** Fetches the 14 required elements defined in the Architecture.
3. **Hashing:** The compiled JSON/PDF is cryptographically hashed (SHA-256).
4. **Publishing:** A static, read-only `EvidencePackage` record is created. It cannot be altered. Any new facts require a new `DiagnosticRun` and a new `EvidencePackage` version.
