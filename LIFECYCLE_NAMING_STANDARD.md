# Lifecycle Naming Standard

## Decision

The domain terminology in this document is canonical for Sprint 2 onward. Sprint 1 remains accepted with provisional names in the running implementation. New modules and documentation must not introduce new dependencies on those provisional names.

## Shipment Lifecycle

| State | Persistence Enum | Meaning |
| :--- | :--- | :--- |
| `Draft` | `DRAFT` | Shipment intent exists but is not commissioned. |
| `Commissioned` | `COMMISSIONED` | Shipment definition is frozen and its contract snapshot is created. |
| `InTransit` | `IN_TRANSIT` | Goods are moving with exactly one active custody window. |
| `Delivered` | `DELIVERED` | Final custody window is closed at the destination. |
| `Accepted` | `ACCEPTED` | Delivered goods passed receipt inspection. Terminal state. |
| `Rejected` | `REJECTED` | Delivered goods failed receipt inspection. Terminal state and diagnosis trigger. |

`Completed` is not a canonical shipment state. It was a Sprint 1 provisional shortcut.

## Shipment Commands And Events

| Command | Canonical Event | Notes |
| :--- | :--- | :--- |
| `CommissionShipment` | `ShipmentCommissioned` | Starts the immutable contract snapshot workflow. |
| `InitiateCustodyTransfer` | `CustodyTransferInitiated` | Records handoff intent. |
| `CompleteCustodyTransfer` | `CustodyTransferred` | Records confirmed receipt or deterministic evidence. |
| `DeliverShipment` | `ShipmentDelivered` | Closes the final custody window. |
| `AcceptShipment` | `ShipmentAccepted` | Final successful receipt outcome. |
| `RejectShipment` | `ShipmentRejected` | Final failed receipt outcome and diagnosis trigger. |

## Participant Commands And Events

| Command | Canonical Event |
| :--- | :--- |
| `RegisterParticipant` | `ParticipantRegistered` |
| `GrantVisibility` | `VisibilityGranted` |

## Sprint 2 Observation Commands And Events

| Command | Canonical Event | Notes |
| :--- | :--- | :--- |
| `ImportCsvObservations` | `ObservationBatchImported` | One event per completed import batch. |
| `AppendObservation` | `ObservationRecorded` | One immutable normalized fact. |
| `EvaluateObservationStream` | `DataQualityAnomalyDetected` | Zero or more anomaly facts. |
| `EvaluateObservationStream` | `QualityAssessmentCompleted` | One deterministic assessment result. |

## Downstream Canonical Commands And Events

| Command | Canonical Event |
| :--- | :--- |
| `SnapshotContractForShipment` | `ContractSnapshotted` |
| `ExecuteDiagnosticRun` | `DiagnosticRunCompleted` |
| `CalculateLossImpact` | `LossImpactCalculated` |
| `OpenClaim` | `ClaimOpened` |

## Legacy Sprint 1 Crosswalk

| Sprint 1 Runtime Name | Canonical Replacement | Migration Rule |
| :--- | :--- | :--- |
| `ParticipantOnboarded` | `ParticipantRegistered` | Existing event remains readable. New code publishes or consumes the canonical name after migration. |
| `ShipmentCreated` | `ShipmentCommissioned` plus the initial custody lifecycle | Do not treat these as exact aliases. The Sprint 1 event is coarse-grained and must be decomposed when TD-004 is implemented. |
| `ShipmentCompleted` | `ShipmentDelivered`, then `ShipmentAccepted` or `ShipmentRejected` | Do not treat these as exact aliases. New diagnosis workflows must use `ShipmentRejected`, not `ShipmentCompleted`. |
| `IN_TRANSIT` | `IN_TRANSIT` | Already canonical. |
| `COMPLETED` | No direct canonical state | Migrate according to business outcome when TD-004 is implemented. |

## Removed Planning Aliases

The following names must not be used in new code or documentation:

| Removed Alias | Canonical Name |
| :--- | :--- |
| `ObservationsImported` | `ObservationBatchImported` |
| `DataQualityAssessed` | `QualityAssessmentCompleted` |
| `DataQualityIssueDetected` | `DataQualityAnomalyDetected` |
| `EvidenceConfidenceScored` | `QualityAssessmentCompleted` |
| `ContractActivated` | `ContractSnapshotted` |
| `DiagnosisCompleted` | `DiagnosticRunCompleted` |
| `ClaimInitiated` | `ClaimOpened` |

## Enforcement Rules

1. New events use past-tense business facts.
2. New consumers use only canonical names.
3. Durable event renames require compatibility handling; existing stored events are never rewritten silently.
4. Sprint 2 observation imports validate shipment existence through an explicit read contract and do not consume provisional `ShipmentCreated`.
5. TD-004 tracks the required runtime migration of the Sprint 1 shipment lifecycle.
