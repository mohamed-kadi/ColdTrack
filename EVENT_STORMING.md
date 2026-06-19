# Event Storming Document (MVP Scope)

This document maps the core workflows of the ColdTrack Supply Chain Claims Intelligence platform, detailing the chronological flow of commands, events, and policies across the bounded contexts.

---

## 1. Shipment Commissioning Workflow
**Bounded Contexts:** Shipment & Custody, Contracts & Compliance.

- **Actors:** Retailer (Anchor Tenant) or Supplier.
- **Commands:** 
  - `CommissionShipment` (Payload: Origin, Destination, Products, Batches, Participants, SLA Template ID).
  - `SnapshotContractForShipment` (System-issued).
- **Domain Events:**
  - `ShipmentCommissioned`
  - `ContractSnapshotted`
- **Policies:**
  - *Policy:* Upon `ShipmentCommissioned`, automatically trigger `SnapshotContractForShipment` to freeze the SLA rules.
- **Read Models:**
  - `ShipmentTrackerView` (Status set to Commissioned).
  - `ActiveContractView` (Populated with frozen rules).
- **External Systems:** Legacy ERP (Optional API consumer of the Commissioned event).
- **Long-Running Processes:** None.

---

## 2. Custody Transfer Workflow
**Bounded Contexts:** Shipment & Custody.

- **Actors:** Retailer Dock Worker, Carrier Driver, Supplier Warehouse Worker.
- **Commands:**
  - `InitiateCustodyTransfer`
  - `CompleteCustodyTransfer` (Closes previous party's window, opens new window).
- **Domain Events:**
  - `CustodyTransferInitiated`
  - `CustodyTransferred` (Includes precise `CustodyWindow` start/end).
- **Policies:**
  - *Policy:* A shipment must be in an active `CustodyWindow` while `InTransit`. Overlapping windows must be rejected.
- **Read Models:**
  - `CustodyChainView` (Updated with historical possession logs).
  - `ShipmentTrackerView` (Status shifts to `InTransit`).
- **External Systems:** None.
- **Long-Running Processes:** None.

---

## 3. Observation Ingestion Workflow
**Bounded Contexts:** Observations & Inspections, Data Quality & Trust.

- **Actors:** Carrier Admin (via CSV Upload), System (via API/Webhook).
- **Commands:**
  - `ImportCsvObservations`
  - `AppendObservation`
  - `EvaluateObservationStream` (System-issued).
- **Domain Events:**
  - `ObservationBatchImported`
  - `ObservationRecorded`
  - `DataQualityAnomalyDetected` (If gap/drift found).
  - `QualityAssessmentCompleted` (Confidence score updated).
- **Policies:**
  - *Policy:* After a batch import completes, asynchronously trigger `EvaluateObservationStream` to detect missing data gaps and calculate the `ConfidenceScore`.
- **Read Models:**
  - `ShipmentObservationTimeline`
  - `ShipmentDataQualityReport`
- **External Systems:** Temperature Logger hardware platform (e.g., Sensitech/Temptale CSV exports).
- **Long-Running Processes:** Background parsing of large CSV files.

---

## 4. Inspection Submission Workflow
**Bounded Contexts:** Observations & Inspections.

- **Actors:** Retailer QA Inspector.
- **Commands:**
  - `SubmitInspectionRecord` (Payload: Pass/Fail, defect types, photos).
- **Domain Events:**
  - `InspectionCompleted`
  - `InspectionFailed` (If result is Fail/Partial).
- **Policies:**
  - *Policy:* If an Inspection is submitted at destination, it must link to the final `CustodyWindow` closing.
- **Read Models:**
  - `InspectionSummary`
- **External Systems:** None.
- **Long-Running Processes:** None.

---

## 5. Shipment Acceptance Workflow
**Bounded Contexts:** Shipment & Custody.

- **Actors:** Retailer QA Inspector.
- **Commands:**
  - `AcceptShipment`
- **Domain Events:**
  - `ShipmentAccepted`
- **Policies:**
  - *Policy:* A shipment cannot be accepted unless it has been marked as `Delivered`.
  - *Policy:* Acceptance completely closes the shipment lifecycle and finalizes the custody chain.
  - *Policy:* Acceptance may trigger the generation of a Compliance Summary.
- **Read Models:**
  - `ShipmentTrackerView` (Status set to Accepted).
  - `ComplianceSummaryView`
- **External Systems:** ERP/WMS (To release stock for put-away).
- **Long-Running Processes:** None.

---

## 6. Shipment Rejection Workflow
**Bounded Contexts:** Shipment & Custody.

- **Actors:** Retailer QA Inspector / Operations Manager.
- **Commands:**
  - `DeliverShipment` (Closes final custody window).
  - `RejectShipment` (Triggered manually or via failed inspection).
- **Domain Events:**
  - `ShipmentDelivered`
  - `ShipmentRejected`
- **Policies:**
  - *Policy:* A shipment cannot be rejected unless it has been marked as `Delivered` (final custody concluded).
  - *Policy:* `ShipmentRejected` automatically triggers the **Diagnostic Execution Workflow**.
- **Read Models:**
  - `ShipmentTrackerView` (Status set to Rejected).
- **External Systems:** ERP/WMS (Alerted to prevent stock put-away).
- **Long-Running Processes:** Initiates the Diagnostics Saga.

---

## 7. Diagnostic Execution Workflow
**Bounded Contexts:** Diagnosis Context.

- **Actors:** System (Triggered by Policy) or Retailer Admin (Manual override).
- **Commands:**
  - `ExecuteDiagnosticRun`
- **Domain Events:**
  - `DiagnosticRunStarted`
  - `DiagnosticRunCompleted`
  - `VerdictIssued` (Contains `ResponsibilityAttribution`, `DecisionTrace`, `ContractId`, and `ContractVersion`).
- **Policies:**
  - *Policy:* The engine must gather data from Contracts, Observations, Custody, and Data Quality before executing.
  - *Policy:* Unattributed fault mathematically defaults to the `Unknown` party type to equal 100%.
  - *Policy:* Every `VerdictIssued` MUST record the exact `ContractId` and `ContractVersion` to ensure the ruleset is permanently reproducible for audits.
- **Read Models:**
  - `DiagnosticSummaryView`
- **External Systems:** None.
- **Long-Running Processes:** Diagnostic execution is an asynchronous, state-driven process (Saga) orchestrating reads across 4 bounded contexts.

---

## 8. Loss Impact Calculation Workflow
**Bounded Contexts:** Loss Impact Context.

- **Actors:** Retailer Admin / Finance Manager.
- **Commands:**
  - `CalculateLossImpact` (Payload: Product value, damaged quantity, operational costs).
- **Domain Events:**
  - `LossImpactCalculated`
- **Policies:**
  - *Policy:* Value cannot be negative. Must execute successfully before a Claim can be officially opened.
- **Read Models:**
  - `FinancialImpactSummary`
- **External Systems:** Optional future fetch from ERP for dynamic SKU pricing.
- **Long-Running Processes:** None.

---

## 9. Claim Creation Workflow
**Bounded Contexts:** Claims Workflow Context.

- **Actors:** System (Policy-driven) or Retailer Admin.
- **Commands:**
  - `OpenClaim`
- **Domain Events:**
  - `ClaimOpened`
- **Policies:**
  - *Policy:* A claim requires a valid `VerdictIssued` event and a `LossImpactCalculated` event to be opened.
  - *Policy:* `ClaimOpened` automatically triggers the **Evidence Package Generation Workflow**.
- **Read Models:**
  - `ActiveClaimsDashboard`
- **External Systems:** Email/Notification gateway (Alerting assigned parties).
- **Long-Running Processes:** None.

---

## 10. Claim Resolution Workflow
**Bounded Contexts:** Claims Workflow Context.

- **Actors:** Supplier Admin, Carrier Admin, Retailer Claims Manager.
- **Commands:**
  - `SubmitResponse`
  - `DisputeClaim`
  - `AcceptClaim`
  - `CloseClaim`
- **Domain Events:**
  - `ClaimResponseSubmitted`
  - `ClaimStatusChanged` (To Disputed, Accepted)
  - `ClaimResolved` (Closed)
- **Policies:**
  - *Policy:* A claim must pass through an intermediary state (Accepted/Disputed) before it can be closed.
- **Read Models:**
  - `ActiveClaimsDashboard`
- **External Systems:** ERP/Finance (to initiate deduction/credit notes based on the resolution).
- **Long-Running Processes:** None.

---

## 11. Evidence Package Generation Workflow
**Bounded Contexts:** Diagnosis Context (or shared platform space).

- **Actors:** System (Triggered by Policy).
- **Commands:**
  - `CompileEvidencePackage`
- **Domain Events:**
  - `EvidencePackageGenerated` (Contains the Cryptographic Hash, storage URL, and `EvidencePackageVersion`).
- **Evidence Manifest:**
  - Contains: `EvidencePackageVersion`, `EvidenceHash`, `DiagnosticRunId`, `ContractVersion`, `ObservationIds`, `InspectionIds`, `ClaimId`, `GeneratedAt`.
- **Policies:**
  - *Policy:* Triggered when a `ClaimOpened` event occurs or when new evidence/diagnostic runs dictate a new version.
  - *Policy:* Must compile the 14 mandatory architectural elements into a static JSON and PDF.
  - *Policy:* Evidence Packages are strictly **append-only**. Existing versions can NEVER be modified.
  - *Policy:* A new version must explicitly reference the `PreviousVersionId`, the newly executed `DiagnosticRunId`, its own `EvidenceHash`, and a `CreationTimestamp`.
  - *Policy:* `EvidenceManifest` is immutable, hashed together with the package, and the `EvidencePackage` must always be reproducible from the manifest.
- **Read Models:**
  - `DiagnosticSummaryView` (Updated with the latest Evidence URL and Version list).
- **External Systems:** AWS S3 (Blob storage for the PDF), PDF Generation Service (e.g., Puppeteer/wkhtmltopdf).
- **Long-Running Processes:** PDF rendering and uploading is an asynchronous background process.

---

## 12. Platform Audit Event Stream (Cross-Cutting Concern)
**Bounded Contexts:** Platform-Wide.

- **Actors:** System (Subscribes to all bounded contexts).
- **Commands:**
  - None (Audit logs are purely event-driven and passive).
- **Domain Events (Captured):**
  - `ShipmentCommissioned`, `ShipmentDelivered`, `ShipmentAccepted`, `ShipmentRejected`, `DiagnosticRunCompleted`, `VerdictIssued`, `LossImpactCalculated`, `ClaimOpened`, `ClaimResolved`, `EvidencePackageGenerated`.
- **Policies:**
  - *Policy:* Audit events are absolutely immutable and cannot be deleted under any circumstances.
  - *Policy:* The audit stream must support forensic investigation. Every audit record must capture: `AuditEventId`, `EventType`, `ActorId`, `Timestamp`, `AggregateId`, `ContextName`, `CorrelationId`, `CausationId`, and raw `Metadata`.
- **Read Models:**
  - `ForensicAuditLogView` (Used by Compliance/System Admins for forensic investigations).
- **External Systems:** Specialized immutability storage (e.g., AWS QLDB) or secure logging clusters (e.g., Datadog, Splunk).
- **Long-Running Processes:** Continuous asynchronous event consumption and persistent storage.

---

## 13. Event Metadata Standard

Define a standard metadata contract for all business-critical events. This is a platform-level convention and not a bounded context concern.

Every event should support:

* `EventId`
* `EventType`
* `EventVersion`
* `OccurredAt`
* `RecordedAt`
* `AggregateId`
* `CorrelationId`
* `CausationId`
* `TenantId`
* `ActorId`

---

## 14. Command Idempotency

All externally triggered commands (e.g., `CommissionShipment`, `RejectShipment`, `AcceptShipment`, `ImportCsvObservations`, `SubmitInspectionRecord`, `OpenClaim`, `SubmitResponse`) must support an `IdempotencyKey`.

- **Rules:**
  - Duplicate commands with the same `IdempotencyKey` must not create duplicate business actions.
  - Retries must be safe.
  - Idempotency must be deterministic.
  - The system must support at-least-once delivery semantics.

---

## 15. Clock Consistency

The platform relies on a dual-time model to support delayed imports and future integrations without corrupting timelines.

- `OccurredAt`: When the event actually happened (e.g., sensor timestamp, inspection performed).
- `RecordedAt`: When the platform received/persisted the event.

- **Rules:**
  - Diagnosis must use `OccurredAt`.
  - Audit investigations may use both.
  - Large gaps between `OccurredAt` and `RecordedAt` should be detectable by Data Quality.

---

## 16. Event Ordering Guidance

Ordering is guaranteed per aggregate, but global cross-aggregate ordering is not guaranteed.

- **Rules:**
  - Aggregate-level ordering required (e.g., for a Shipment: `ShipmentCommissioned` -> `CustodyTransferred` -> `ShipmentDelivered` -> `ShipmentRejected` must remain ordered).
  - Global ordering not required to support scalability while maintaining consistency.
