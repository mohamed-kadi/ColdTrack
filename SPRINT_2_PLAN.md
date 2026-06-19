# Sprint 2 Plan: Data Ingestion And Trust Scoring

## Status

- **Planning Status:** Ready for implementation
- **Accepted Baseline:** Sprint 1 accepted on 2026-05-31
- **Canonical Terminology:** [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md)
- **Domain Model:** [`SPRINT_2_DOMAIN_MODEL.md`](SPRINT_2_DOMAIN_MODEL.md)
- **Deferred Work:** [`TECHNICAL_DEBT_REGISTER.md`](TECHNICAL_DEBT_REGISTER.md)

## Goal

Allow users to upload environmental observation CSV files for existing shipments, preserve raw facts immutably, normalize valid temperature readings, and calculate a deterministic quality assessment without modifying source evidence.

## Scope

### In Scope

- New `observationsinspections` module for CSV ingestion and immutable normalized observations.
- New `dataqualitytrust` module for deterministic quality assessment.
- Shipment existence validation through an explicit shared read contract.
- Localized transactional outboxes and idempotent event consumption.
- CSV upload UI on the shipment detail screen.
- Observation timeline and quality summary APIs.

### Out Of Scope

- RBAC and participant visibility remediation.
- Custody-ledger remediation.
- Full shipment lifecycle remediation.
- Shipment items and contract snapshots.
- Inspection submission UI and API.
- Diagnosis, verdicts, and responsibility attribution.

The out-of-scope architecture items remain tracked in [`TECHNICAL_DEBT_REGISTER.md`](TECHNICAL_DEBT_REGISTER.md).

## Canonical Flow

1. The API receives `POST /api/shipments/{id}/observations/import` with a CSV file and an idempotency key.
2. `observationsinspections` validates shipment existence through `ShipmentQueryContract`.
3. The module stores import metadata, the raw file checksum, and immutable raw row outcomes.
4. Valid UTC temperature rows are appended as immutable `Observation` facts.
5. The aggregate state and `ObservationRecorded` plus `ObservationBatchImported` events are stored atomically in `observationsinspections_outbox_events`.
6. The outbox relay publishes `ObservationBatchImported`.
7. An idempotent `dataqualitytrust` consumer loads the immutable batch through `ObservationBatchQueryContract`.
8. The consumer evaluates versioned deterministic rules and stores `QualityAssessment` plus any `Anomaly` records.
9. The assessment and `DataQualityAnomalyDetected` plus `QualityAssessmentCompleted` events are stored atomically in `dataqualitytrust_outbox_events`.
10. The UI reads the observation timeline and quality summary.

## Module Design

### `shared/contracts`

Add query-only contracts:

- `ShipmentQueryContract.exists(UUID tenantId, UUID shipmentId)`
- `ObservationBatchQueryContract.getBatch(UUID tenantId, UUID batchId)`

These contracts are read-only and comply with ADR-0001. Sprint 2 must not call another module's command handler or access another module's tables.

### `observationsinspections`

Domain:

- `ObservationStream`
- `ObservationImportBatch`
- `Observation`
- `ObservationType.TEMPERATURE`
- `ObservationSource.CSV_IMPORT`
- `ObservationRecorded`
- `ObservationBatchImported`

Application:

- `ImportCsvObservations`
- `ListShipmentObservations`
- `GetObservationImport`

Infrastructure:

- Append-only repositories.
- CSV parser adapter.
- Localized outbox adapter.
- Database enforcement preventing updates and deletes of immutable observation facts.

Presentation:

- `POST /api/shipments/{id}/observations/import`
- `GET /api/shipments/{id}/observations`
- `GET /api/shipments/{id}/observations/imports/{batchId}`

### `dataqualitytrust`

Domain:

- `QualityAssessment`
- `DataQualityAnomaly`
- `ConfidenceScore`
- `QualityPolicyVersion`
- `FutureTimestamp`
- `MissingTimestamp`
- `DuplicateObservation`
- `UnorderedSequence`
- `MissingDataGap`
- `DataQualityAnomalyDetected`
- `QualityAssessmentCompleted`

Application:

- Idempotent `ObservationBatchImported` consumer.
- `EvaluateObservationStream`.
- `GetShipmentDataQualityReport`.

Infrastructure:

- Quality assessment repository.
- Processed-event repository for idempotency.
- Localized outbox adapter.

Presentation:

- `GET /api/shipments/{id}/data-quality`

## CSV Contract

Required columns:

```text
occurred_at,temperature_c
```

Optional columns:

```text
source_reference
```

Rules:

- `occurred_at` must be an ISO-8601 UTC timestamp.
- `temperature_c` must parse as a decimal number.
- Raw import rows are preserved even when normalization fails.
- Invalid rows do not become normalized `Observation` facts.
- Corrections are appended as new rows; existing facts are never modified.

## Deterministic Quality Policy V1

The initial policy is versioned as `QUALITY_POLICY_V1`.

| Rule | Result |
| :--- | :--- |
| Missing or malformed timestamp | Reject normalized row and emit anomaly. |
| Timestamp later than ingestion time plus five minutes | Reject normalized row and emit anomaly. |
| Missing or malformed temperature | Reject normalized row and emit anomaly. |
| Duplicate timestamp and source reference | Keep the first normalized row, preserve the duplicate raw row, and emit anomaly. |
| Input sequence not ordered by timestamp | Preserve facts, emit anomaly, and apply penalty. |
| Gap greater than 15 minutes between normalized rows | Emit anomaly and apply penalty. |

Confidence score:

```text
base_score = valid_normalized_rows / max(total_raw_rows, 1)
gap_penalty = min(0.50, missing_gap_count * 0.05)
unordered_penalty = 0.05 when any unordered sequence exists, otherwise 0
confidence_score = max(0, base_score - gap_penalty - unordered_penalty)
```

The stored assessment includes the policy version so later formula changes do not invalidate historical results.

## Database Migrations

### `V1_4__platform_idempotency_keys.sql`

- `platform_idempotency_keys`
- Stores tenant-scoped external command keys, command type, status, response payload, and expiration.
- Required before exposing `ImportCsvObservations`.

### `V2_0__observationsinspections_init.sql`

- `observationsinspections_import_batches`
- `observationsinspections_import_rows`
- `observationsinspections_observations`
- `observationsinspections_outbox_events`
- Append-only enforcement for normalized observations and raw import rows.
- Index on `(tenant_id, shipment_id, occurred_at)`.

### `V2_1__dataqualitytrust_init.sql`

- `dataqualitytrust_quality_assessments`
- `dataqualitytrust_anomalies`
- `dataqualitytrust_processed_events`
- `dataqualitytrust_outbox_events`
- Unique consumer idempotency constraint on `(consumer_name, event_id)`.

Every table must include `tenant_id` and remain owned by its bounded context.

## UI Work

- Add an observation CSV upload action to shipment detail.
- Display import status, row counts, rejected-row reasons, confidence score, and quality anomalies.
- Display the chronological normalized observation timeline.
- Do not display an observation as trusted by mutating its source row; derive trust from the assessment read model.

## Testing

### Unit

- CSV normalization rules.
- UTC timestamp parsing.
- Every `QUALITY_POLICY_V1` rule.
- Confidence-score determinism and boundary values.
- Duplicate and gap handling.

### Integration

- PostgreSQL Testcontainers applies the platform idempotency prerequisite and both Sprint 2 module migrations.
- Observation rows reject `UPDATE` and `DELETE`.
- Import aggregate and outbox events commit atomically.
- Quality assessment and outbox events commit atomically.
- Duplicate `ObservationBatchImported` delivery does not create duplicate assessments.

### End To End

1. Log in and create a shipment using the accepted Sprint 1 API.
2. Upload a CSV containing valid rows, a future timestamp, a malformed timestamp, and a gap.
3. Verify raw rows are preserved.
4. Verify only valid rows appear in the normalized observation timeline.
5. Relay the outbox event.
6. Verify a deterministic quality report, anomalies, and confidence score.
7. Re-deliver the batch event and verify idempotency.

## Implementation Order

1. Add the platform command-idempotency migration, shared query contracts, and shipment query adapter.
2. Add `observationsinspections` domain model and migrations.
3. Add CSV import application service, outbox adapter, APIs, and integration tests.
4. Add `dataqualitytrust` domain model and migrations.
5. Add idempotent event consumer, quality policy, APIs, and tests.
6. Add the frontend upload and quality-summary UI.
7. Run the full Maven package build with Docker-backed PostgreSQL Testcontainers.

## Definition Of Done

- Canonical Sprint 2 events are used exclusively.
- Raw facts are append-only and immutable.
- Quality assessment never updates observation rows.
- Cross-module communication uses outbox events or explicit shared read contracts only.
- Duplicate event delivery is safe.
- ArchUnit rules cover the new modules.
- Docker-backed `mvn package` passes with zero skipped tests.
