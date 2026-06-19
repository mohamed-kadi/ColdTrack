# Sprint 2 Domain Model

## Status

- **Planning Status:** Approved input for Sprint 2 implementation
- **Modules:** `observationsinspections`, `dataqualitytrust`
- **Canonical Terminology:** [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md)
- **Implementation Plan:** [`SPRINT_2_PLAN.md`](SPRINT_2_PLAN.md)
- **Deferred Architecture Work:** [`TECHNICAL_DEBT_REGISTER.md`](TECHNICAL_DEBT_REGISTER.md)

## Scope Rules

Sprint 2 records environmental facts and assesses their reliability. It does not diagnose failures, assign responsibility, modify shipment lifecycle state, or remediate deferred Sprint 1 architecture debt.

All recorded observations are append-only. Quality assessment reads immutable evidence and creates assessment records; it never updates observation facts.

## Aggregate Summary

| Module | Aggregate Root | Sprint 2 Scope | Purpose |
| :--- | :--- | :--- | :--- |
| `observationsinspections` | `ObservationImportBatch` | Implement | Preserves a CSV import, its checksum, and immutable row outcomes. |
| `observationsinspections` | `ObservationStream` | Implement | Appends normalized observations for one shipment. |
| `observationsinspections` | `InspectionRecord` | Reserve only | Defines the future inspection boundary without implementing inspection submission in Sprint 2. |
| `dataqualitytrust` | `QualityAssessment` | Implement | Produces an immutable, versioned confidence assessment and anomaly list for one imported batch. |

## Module: `observationsinspections`

### Aggregate: `ObservationImportBatch`

#### Aggregate Root

`ObservationImportBatch`

The root represents one CSV upload for one shipment. It owns the immutable import-row outcomes and produces the batch-level event that triggers asynchronous quality assessment.

Owned entities:

- `ObservationImportRow`

#### Invariants

1. A batch belongs to exactly one `tenantId` and one `shipmentId`.
2. Shipment existence is validated through `ShipmentQueryContract` before the batch is created.
3. The upload must include an `IdempotencyKey`. A repeated key for the same tenant and command returns the original result rather than creating another batch.
4. The raw file checksum is recorded before parsing begins.
5. Every preserved CSV row has a unique positive row number inside the batch.
6. Every processed row has exactly one terminal outcome: `NORMALIZED`, `REJECTED`, or `DUPLICATE`.
7. A normalized row references exactly one appended `ObservationId`.
8. A rejected row records at least one rejection reason and does not reference an appended observation.
9. A duplicate row preserves the received raw content but does not append a second normalized observation.
10. A batch cannot complete until every preserved row has a terminal outcome.
11. A completed or rejected batch is immutable.
12. `ObservationBatchImported` is emitted exactly once, only when processing completes.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `ImportCsvObservations` | External application command | Validates the idempotency key and shipment, creates the batch, preserves rows, and orchestrates normalization. |
| `StartObservationImport` | Internal aggregate command | Moves an accepted upload into processing. |
| `RecordObservationImportRow` | Internal aggregate command | Appends an immutable raw row and its terminal outcome. |
| `CompleteObservationImport` | Internal aggregate command | Finalizes row counts and emits `ObservationBatchImported`. |
| `RejectObservationImport` | Internal aggregate command | Terminates a structurally invalid upload, such as a file missing required headers. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `ObservationBatchImported` | Once all rows have terminal outcomes | `batchId`, `shipmentId`, checksum, total row count, normalized count, rejected count, duplicate count |

The event uses the standard metadata envelope: `eventId`, `eventType`, `eventVersion`, `tenantId`, `actorId`, `aggregateId`, `correlationId`, `causationId`, `occurredAt`, and `recordedAt`.

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `ObservationImportBatchId` | Batch identifier. |
| `ShipmentId` | Shipment reference validated through a shared read contract. |
| `IdempotencyKey` | External-command retry identity. |
| `CsvFileChecksum` | Content hash proving which file was processed. |
| `ImportBatchStatus` | `RECEIVED`, `PROCESSING`, `COMPLETED`, or `REJECTED`. |
| `ImportRowNumber` | Positive row position inside the uploaded file. |
| `RawCsvRow` | Exact received row content. |
| `ImportRowOutcome` | `NORMALIZED`, `REJECTED`, or `DUPLICATE`. |
| `ImportRejectionReason` | Machine-readable parse or validation failure. |
| `ImportRowCounts` | Total, normalized, rejected, and duplicate row totals. |
| `SourceReference` | Optional logger-provided source identity. |
| `RecordedAt` | Platform ingestion timestamp. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `ObservationImportBatchRepository` | Save a new batch, append immutable row outcomes, and find a batch by tenant and batch ID. It must reject mutation after a terminal state. |
| `ObservationImportQuery` | Read import status and row outcomes for the API without exposing persistence entities. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `ImportCsvObservations` | `RECEIVED` | Created only after shipment and idempotency checks pass. |
| `RECEIVED` | `StartObservationImport` | `PROCESSING` | Parsing begins. |
| `RECEIVED` | `RejectObservationImport` | `REJECTED` | Used for structurally invalid files. |
| `PROCESSING` | `RecordObservationImportRow` | `PROCESSING` | Appends one immutable row outcome. |
| `PROCESSING` | `CompleteObservationImport` | `COMPLETED` | Allowed only when every preserved row has an outcome. |
| `COMPLETED` | Any mutation command | Rejected | Completed batches are immutable. |
| `REJECTED` | Any mutation command | Rejected | Rejected batches are immutable. A corrected file is a new batch. |

### Aggregate: `ObservationStream`

#### Aggregate Root

`ObservationStream`

The root is identified by `tenantId` and `shipmentId`. It is a logical high-volume append boundary, not a requirement to load every historical row into memory before appending a fact.

Owned entities:

- `Observation`

#### Implementation Guidance

- `ObservationStream` must support append-only behavior.
- Implementations must not load the full historical stream to append a new observation.
- Appending a normalized observation should validate only the new observation and required lightweight context.
- Historical observations should be accessed through query methods, pagination, or time-range reads.
- `ObservationStreamRepository` must expose append and read operations only.
- No update or delete methods are allowed.
- Future high-volume optimization may use partitioning or time-series storage without changing the domain model.

#### Invariants

1. A stream belongs to exactly one tenant and shipment.
2. Only normalized observations are appended.
3. Every observation has a unique `ObservationId`.
4. Every observation has a valid UTC `OccurredAt` timestamp.
5. Every observation records a platform-controlled `RecordedAt` timestamp.
6. A Sprint 2 temperature observation contains a valid decimal `TemperatureCelsius`.
7. A CSV observation records `CSV_IMPORT` as its source and references its import batch.
8. Existing observations are never updated or deleted.
9. Corrections are appended as new observations; prior facts remain available.
10. Duplicate source facts are preserved as import rows but are not appended as second normalized observations.
11. `ObservationRecorded` is emitted once for every successful append.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `AppendObservation` | Internal domain command | Appends one normalized immutable fact and emits `ObservationRecorded`. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `ObservationRecorded` | After one normalized observation is appended | `observationId`, `shipmentId`, `batchId`, observation type, payload, source, optional source reference, `occurredAt`, `recordedAt` |

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `ObservationStreamId` | Logical stream identity derived from tenant and shipment. |
| `ObservationId` | Immutable fact identifier. |
| `ShipmentId` | Shipment associated with the stream. |
| `ObservationImportBatchId` | Source batch reference. |
| `ObservationType` | `TEMPERATURE` for Sprint 2. |
| `TemperatureCelsius` | Decimal temperature payload. |
| `ObservationSource` | `CSV_IMPORT` for Sprint 2. |
| `SourceReference` | Optional logger-provided source identity. |
| `OccurredAt` | UTC physical-world timestamp from the logger. |
| `RecordedAt` | Platform ingestion timestamp. |
| `SupersededObservationId` | Optional future correction reference; corrections remain append-only. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `ObservationStreamRepository` | Append immutable observations and list observations by tenant, shipment, and time range. No update or delete methods are allowed. |
| `ObservationTimelineQuery` | Return the chronological normalized observation timeline for API reads. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| Empty stream | `AppendObservation` | Active stream | Appends the first immutable fact. |
| Active stream | `AppendObservation` | Active stream | Appends another immutable fact. Existing facts do not transition. |
| Any state | Update or delete | Rejected | ADR-0013 prohibits mutation and deletion. |

### Aggregate: `InspectionRecord`

#### Scope Status

Reserved aggregate boundary. Do not implement inspection submission during Sprint 2.

#### Aggregate Root

`InspectionRecord`

The root will represent a formal human QA inspection linked to a shipment state or custody window.

Owned entities:

- `InspectionItem`
- `InspectionAttachment`

#### Invariants

1. An inspection belongs to one tenant and shipment.
2. An inspection is explicitly linked to a custody window or shipment receipt state.
3. A submitted inspection has an inspector participant, UTC occurrence timestamp, and result.
4. A submitted inspection is immutable; corrections create a new inspection record.
5. `FAIL` and `PARTIAL` results emit `InspectionFailed`.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `SubmitInspectionRecord` | Deferred external command | Records the formal inspection result. |

#### Events

| Event | When Emitted |
| :--- | :--- |
| `InspectionCompleted` | Every submitted inspection. |
| `InspectionFailed` | Submitted inspection result is `FAIL` or `PARTIAL`. |

#### Value Objects

`InspectionId`, `ShipmentId`, `CustodyWindowId`, `InspectorParticipantId`, `InspectionResult`, `InspectionItem`, `DefectType`, `AttachmentReference`, and `OccurredAt`.

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `InspectionRecordRepository` | Deferred repository for immutable submitted inspections. |

#### State Transitions

| Current State | Command | Next State |
| :--- | :--- | :--- |
| None | `SubmitInspectionRecord` with `PASS` | `SUBMITTED_PASS` |
| None | `SubmitInspectionRecord` with `FAIL` | `SUBMITTED_FAIL` |
| None | `SubmitInspectionRecord` with `PARTIAL` | `SUBMITTED_PARTIAL` |
| Any submitted state | Any mutation command | Rejected |

## Module: `dataqualitytrust`

### Aggregate: `QualityAssessment`

#### Aggregate Root

`QualityAssessment`

The root represents one deterministic evaluation of one immutable observation import batch under one quality-policy version. It owns the resulting anomalies.

Owned entities:

- `DataQualityAnomaly`

#### Invariants

1. An assessment belongs to exactly one tenant, shipment, import batch, and quality-policy version.
2. Assessment input is loaded through `ObservationBatchQueryContract`; this module never accesses observation tables directly.
3. Assessment input is immutable.
4. A completed assessment is immutable.
5. The same input batch and policy version must always produce the same score and anomaly set.
6. `ConfidenceScore` is always between `0.0` and `1.0`, inclusive.
7. Every anomaly has an `AnomalyType` and references the affected row, observation, or time window when applicable.
8. Data quality assessment never updates or deletes observations or raw import rows.
9. One completed assessment exists per tenant, batch, and policy version.
10. Duplicate delivery of `ObservationBatchImported` does not create a second assessment.
11. `DataQualityAnomalyDetected` is emitted once per detected anomaly.
12. `QualityAssessmentCompleted` is emitted exactly once after the assessment is complete.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `EvaluateObservationStream` | System-issued application command | Evaluates one imported batch using a named policy version, records anomalies, calculates confidence, and completes the assessment. |

The Sprint 2 trigger is the idempotent consumer of `ObservationBatchImported`.

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `DataQualityAnomalyDetected` | Once per anomaly during assessment completion | `assessmentId`, `shipmentId`, `batchId`, policy version, anomaly type, affected reference, explanation |
| `QualityAssessmentCompleted` | Once after deterministic evaluation completes | `assessmentId`, `shipmentId`, `batchId`, policy version, confidence score, score breakdown, anomaly counts |

Both events preserve the correlation ID from `ObservationBatchImported` and use its event ID as their causation ID.

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `QualityAssessmentId` | Assessment identifier. |
| `ShipmentId` | Shipment being assessed. |
| `ObservationImportBatchId` | Immutable input batch reference. |
| `QualityPolicyVersion` | `QUALITY_POLICY_V1` for Sprint 2. |
| `ConfidenceScore` | Decimal value from `0.0` to `1.0`. |
| `ScoreBreakdown` | Base score, gap penalty, unordered-sequence penalty, and final score. |
| `DataQualityAnomalyId` | Immutable anomaly identifier. |
| `AnomalyType` | `MISSING_TIMESTAMP`, `MALFORMED_TIMESTAMP`, `FUTURE_TIMESTAMP`, `MISSING_TEMPERATURE`, `MALFORMED_TEMPERATURE`, `DUPLICATE_OBSERVATION`, `UNORDERED_SEQUENCE`, or `MISSING_DATA_GAP`. |
| `AffectedReference` | Row ID, observation ID, or gap time window supporting an anomaly. |
| `GapWindow` | Start, end, and duration for a missing-data interval. |
| `EvaluatedAt` | Platform timestamp when scoring completed. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `QualityAssessmentRepository` | Save a completed immutable assessment and its anomalies; find by tenant, batch, and policy version; find the latest assessment for a shipment. |
| `ShipmentDataQualityReportQuery` | Return the assessment summary and anomalies for API reads. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `EvaluateObservationStream` | `PENDING` | Created only after the idempotency guard accepts the triggering event. |
| `PENDING` | Complete deterministic rules | `COMPLETED` | Stores score and anomalies atomically, then publishes outbox events. |
| `PENDING` | Technical failure | Rolled back | No partial assessment is committed; the event remains retryable. |
| `COMPLETED` | Same event delivered again | No transition | Idempotency guard returns the existing result. |
| `COMPLETED` | Evaluate under a new policy version | New aggregate | Historical assessments remain immutable. |

## Supporting Persistence That Is Not An Aggregate

| Component | Purpose |
| :--- | :--- |
| `CommandIdempotencyRepository` | Stores external `IdempotencyKey` results in `platform_idempotency_keys` for `ImportCsvObservations` so retries return the original response. |
| `ProcessedEventRepository` | Stores `(consumerName, eventId)` for the `ObservationBatchImported` consumer to guarantee safe duplicate delivery. |
| `ObservationsInspectionsOutbox` | Persists `ObservationRecorded` and `ObservationBatchImported` in the same transaction as observation writes. |
| `DataQualityTrustOutbox` | Persists `DataQualityAnomalyDetected` and `QualityAssessmentCompleted` in the same transaction as assessment writes. |

## Cross-Module Contracts

| Contract | Owner | Consumer | Purpose |
| :--- | :--- | :--- | :--- |
| `ShipmentQueryContract` | `shipmentcustody` | `observationsinspections` | Confirm that the target shipment exists before accepting an import. |
| `ObservationBatchQueryContract` | `observationsinspections` | `dataqualitytrust` | Read one immutable import batch for deterministic assessment. |

These are query-only contracts. Cross-module writes occur through outbox events.

## Sprint 2 Domain Completion Criteria

1. Implemented aggregates are framework-free pure Java.
2. All aggregate invariants have unit tests.
3. Observation persistence exposes append and read operations only.
4. Database permissions or triggers reject observation-row `UPDATE` and `DELETE`.
5. Every domain event follows the standard metadata envelope.
6. External command retries are idempotent.
7. Duplicate `ObservationBatchImported` delivery is idempotent.
8. Quality assessment is deterministic for the same batch and policy version.
9. Inspection code is not added during Sprint 2.
