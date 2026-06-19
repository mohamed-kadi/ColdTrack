# Sprint 3 Plan: Contract Snapshots, Evidence, Diagnosis, And Verdicts

## Status

- **Planning Status:** Draft for review
- **Accepted Baseline:** Sprint 2 complete and approved
- **Domain Model:** [`SPRINT_3_DOMAIN_MODEL.md`](SPRINT_3_DOMAIN_MODEL.md)
- **Runtime Stack:** Java 17, Spring Boot 3, PostgreSQL, Flyway
- **Verification Stack:** JUnit 5, Testcontainers, ArchUnit

Sprint 3 introduces the first defensible diagnosis foundation. It must not modify Sprint 2 behavior except for critical bugs discovered during implementation.

## Goal

Build a deterministic, auditable path from immutable contract terms and evidence to a diagnostic run, responsibility attribution, and issued verdict.

## Scope

### In Scope

- `contractscompliance` module
  - Versioned immutable contract snapshots.
  - Shipment-scoped compliance thresholds required by diagnosis.
- `evidence` module foundation
  - Reproducible evidence package manifests.
  - Manifest item hashes and immutable evidence references.
- `diagnosis` module
  - Diagnostic runs.
  - Deterministic rule evaluation.
  - Responsibility attribution.
  - Verdict issuance.
- Shared query-only contracts required to gather immutable inputs.
- Localized transactional outboxes for Sprint 3 events.

### Out Of Scope

- Claims workflow.
- Loss impact.
- AI chatbot.
- Traccar.
- Real-time IoT.
- Route optimization.
- Predictive analytics.
- Advanced dashboards.

## Non-Negotiable Rules

1. Diagnosis must be deterministic.
2. AI must not assign fault, determine responsibility, or generate verdicts.
3. Diagnosis must consume immutable inputs only.
4. Contract snapshots must be versioned and immutable.
5. Evidence packages must be reproducible from their manifest and referenced immutable data.
6. Diagnosis must not mutate observations, quality assessments, shipments, contract snapshots, or evidence packages.
7. Cross-module reads must use `shared/contracts` only.
8. Cross-module writes must use events only.
9. Java 17 must be preserved. No Java 21 language features or build requirements are allowed.

## ADR Alignment

| ADR | Sprint 3 Design Response |
| :--- | :--- |
| ADR-0001 No Cross-Module Database Access | Each Sprint 3 module owns its tables. Evidence and diagnosis gather inputs through shared query contracts only. |
| ADR-0004 Deterministic Diagnosis | The diagnostic engine receives an immutable input object, performs no repository reads, performs no external calls, reads no current time, and generates no random values during evaluation. |
| ADR-0005 AI Cannot Assign Fault | Sprint 3 introduces no AI path. Verdicts and responsibility attributions are generated only by deterministic rules. |
| ADR-0006 Event-Driven Internal Architecture | Cross-module state changes are represented by domain events and localized outboxes. No module calls another module's command handler. |
| ADR-0007 Immutable Evidence Packages | Evidence packages are append-only; changes create a new package version. Manifest tables reject update and delete operations. |
| ADR-0011 Event Metadata Standard | Sprint 3 events use `eventId`, `eventType`, `eventVersion`, `tenantId`, `actorId`, `aggregateId`, `correlationId`, `causationId`, `occurredAt`, and `recordedAt`. No `eventStore` field is introduced. |
| ADR-0012 Transactional Outbox Pattern | Every Sprint 3 published event is persisted in the owning module outbox in the same transaction as the aggregate change. Consumers are idempotent. |
| ADR-0013 Append-Only Observations | Diagnosis reads observation evidence through shared contracts and never updates observation tables. |
| ADR-0014 Evidence Reproducibility | Evidence manifests record exact immutable references, versions, hashes, and policy versions required to reproduce diagnosis years later. |

## Shared Contract Plan

Sprint 3 will add or extend query-only contracts under `shared/contracts`. These contracts expose immutable snapshots and projections only. They must not expose persistence entities.

| Contract | Owner | Consumers | Purpose |
| :--- | :--- | :--- | :--- |
| `ShipmentEvidenceQueryContract` | `shipmentcustody` | `evidence`, `diagnosis` | Read immutable shipment lifecycle and custody evidence for one tenant-owned shipment. |
| `ParticipantQueryContract` | `networktrust` | `contractscompliance`, `diagnosis` | Validate participant references used in contract snapshots and responsibility attribution. |
| `ObservationEvidenceQueryContract` | `observationsinspections` | `evidence`, `diagnosis` | Read immutable normalized observations and import references for a shipment or evidence window. |
| `QualityAssessmentQueryContract` | `dataqualitytrust` | `evidence`, `diagnosis` | Read immutable quality assessments and anomaly evidence. |
| `ContractSnapshotQueryContract` | `contractscompliance` | `evidence`, `diagnosis` | Read versioned immutable contract snapshots. |
| `EvidencePackageQueryContract` | `evidence` | `diagnosis` | Read sealed evidence package manifests and references. |

## Canonical Sprint 3 Flow

1. A user creates a shipment contract snapshot through `contractscompliance`.
2. `contractscompliance` validates shipment and participant references through shared contracts, stores an immutable snapshot, and emits `ContractSnapshotCreated`.
3. A user creates an evidence package for a shipment and selected contract snapshot.
4. `evidence` gathers immutable inputs through shared contracts, records exact references and hashes, seals the manifest, and emits `EvidenceManifestCreated`.
5. A user starts a diagnostic run for the sealed evidence package.
6. `diagnosis` loads the sealed manifest through `EvidencePackageQueryContract`, maps it to an immutable `DiagnosticInput`, and evaluates `DIAGNOSIS_POLICY_V1`.
7. The diagnostic run records deterministic rule evaluations and responsibility attribution without mutating source evidence.
8. `diagnosis` issues an immutable verdict and emits `DiagnosticRunCompleted`, `ResponsibilityAttributed`, and `VerdictIssued`.
9. APIs expose snapshots, evidence packages, diagnostic runs, and verdicts as read models.

## Phase 1: Contract Snapshot Domain And APIs

### Goal

Create the `contractscompliance` module foundation for shipment-scoped, versioned, immutable contract snapshots.

### Business Value

Diagnosis cannot be defensible unless the exact rules in force at evaluation time are preserved. Contract snapshots provide the frozen threshold and responsibility terms used by later diagnostic runs.

### Aggregates

- `ContractSnapshot`

### Commands

- `CreateContractSnapshot`
- `SupersedeContractSnapshot`

`SupersedeContractSnapshot` creates a new immutable snapshot version. It does not mutate the previous snapshot.

### Events

- `ContractSnapshotCreated`

### APIs

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/shipments/{id}/contract-snapshots` | Create a new immutable contract snapshot for a shipment. |
| `GET /api/shipments/{id}/contract-snapshots` | List contract snapshots for a shipment by version and creation time. |
| `GET /api/shipments/{id}/contract-snapshots/{snapshotId}` | Return one snapshot with immutable terms and version metadata. |

### Database Migrations

- `V3_0__contractscompliance_init.sql`

Planned tables:

- `contractscompliance_contract_snapshots`
- `contractscompliance_contract_snapshot_terms`
- `contractscompliance_outbox_events`

Ownership and immutability:

- Owned exclusively by `contractscompliance`.
- No cross-module foreign keys.
- Snapshot and term rows reject `UPDATE` and `DELETE`.
- Version uniqueness is enforced by tenant, shipment, and version.

### Tests

- Unit tests for snapshot versioning, threshold validation, and immutability.
- Integration tests for snapshot persistence, outbox writes, and database immutability.
- API tests for create, list, get, tenant isolation, invalid thresholds, and participant-reference validation.
- ArchUnit tests for module isolation and framework-free domain code.

### Acceptance Criteria

1. Contract snapshots are immutable after creation.
2. Multiple versions can exist for the same tenant and shipment.
3. Temperature threshold terms require a valid minimum and maximum.
4. Participant references are validated through `ParticipantQueryContract` only.
5. Shipment existence is validated through `ShipmentEvidenceQueryContract` or `ShipmentQueryContract` only.
6. `ContractSnapshotCreated` is stored in the localized outbox with the approved event metadata envelope.

## Phase 2: Evidence Manifest Foundation

### Goal

Create the `evidence` module foundation for reproducible, immutable evidence package manifests.

### Business Value

Users need to prove which data was used by diagnosis. Evidence manifests bind contract snapshots, observations, quality assessments, shipment lifecycle evidence, and future inspection references into one reproducible package.

### Aggregates

- `EvidencePackage`

Owned entities:

- `EvidenceManifestItem`

### Commands

- `CreateEvidencePackage`
- `SealEvidenceManifest`

### Events

- `EvidenceManifestCreated`

### APIs

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/shipments/{id}/evidence-packages` | Build and seal an immutable evidence manifest for a shipment. |
| `GET /api/shipments/{id}/evidence-packages` | List sealed evidence packages for a shipment. |
| `GET /api/shipments/{id}/evidence-packages/{packageId}` | Return manifest metadata, item references, item hashes, and package checksum. |

### Database Migrations

- `V3_1__evidence_init.sql`

Planned tables:

- `evidence_packages`
- `evidence_manifest_items`
- `evidence_outbox_events`

Ownership and immutability:

- Owned exclusively by `evidence`.
- No cross-module foreign keys.
- `evidence_packages` stores `PolicyVersionSet` values for contract snapshot, quality policy, evidence manifest policy, and diagnosis policy versions.
- Package and manifest item rows reject `UPDATE` and `DELETE`.
- A new package version is created when referenced evidence changes.

### Tests

- Unit tests for package checksum determinism and manifest item validation.
- Integration tests for manifest persistence, immutability, and outbox atomicity.
- Contract-boundary tests proving evidence reads other modules only through shared contracts.
- API tests for create, list, get, missing input references, and tenant isolation.

### Acceptance Criteria

1. A sealed evidence package is immutable.
2. The same manifest item set produces the same package checksum.
3. Manifest items record source module, reference type, reference ID, version where applicable, and content hash.
4. The evidence package records a `PolicyVersionSet` containing `contractSnapshotVersion`, `qualityPolicyVersion`, `evidenceManifestPolicyVersion`, and `diagnosisPolicyVersion`.
5. Missing Sprint 2 inspection data is represented as an explicit empty inspection set reference, not by implementing inspections.
6. Evidence package creation does not mutate shipments, observations, quality assessments, or contract snapshots.
7. `EvidenceManifestCreated` is stored in the localized outbox with the approved metadata envelope.

## Phase 3: DiagnosticRun And Deterministic Rule Evaluation

### Goal

Create the `diagnosis` module foundation for deterministic diagnostic runs using sealed evidence packages and versioned diagnosis rules.

### Business Value

The platform moves from raw evidence and trust scoring to a reproducible answer about whether a shipment violated contract terms and which evidence supports that conclusion.

### Aggregates

- `DiagnosticRun`

Owned entities:

- `DiagnosticRuleEvaluation`

### Commands

- `RunDiagnosis`

### Events

- `DiagnosticRunCompleted`

### APIs

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/shipments/{id}/diagnostic-runs` | Run deterministic diagnosis against a sealed evidence package and policy version. |
| `GET /api/shipments/{id}/diagnostic-runs` | List diagnostic runs for a shipment. |
| `GET /api/shipments/{id}/diagnostic-runs/{runId}` | Return one run, policy version, input hash, rule evaluations, and result summary. |

### Database Migrations

- `V3_2__diagnosis_runs_init.sql`

Planned tables:

- `diagnosis_diagnostic_runs`
- `diagnosis_rule_evaluations`
- `diagnosis_outbox_events`

Ownership and immutability:

- Owned exclusively by `diagnosis`.
- No cross-module foreign keys.
- `diagnosis_diagnostic_runs` stores `PolicyVersionSet` values for contract snapshot, quality policy, evidence manifest policy, and diagnosis policy versions.
- Completed diagnostic runs and rule evaluations reject `UPDATE` and `DELETE`.
- A uniqueness constraint prevents duplicate completed runs for tenant, evidence package, and policy version unless an explicit rerun version is requested.

### Tests

- Unit tests for `DIAGNOSIS_POLICY_V1` threshold breach detection, custody-window mapping, quality-score modifiers, and deterministic input hashing.
- Unit tests proving the rule engine does not read repositories, current time, random values, or external services.
- Reproducibility tests proving the same evidence package produces the same `DiagnosticInputHash` across repeated runs, application restarts, and database reloads.
- Integration tests for diagnostic persistence, outbox writes, duplicate-run idempotency, and immutable rows.
- API tests for run creation, get, list, missing evidence package, policy version validation, and tenant isolation.
- ArchUnit tests blocking AI dependencies in diagnosis domain and application code.

### Acceptance Criteria

1. The same immutable evidence package and diagnosis policy version always produce the same rule evaluations.
2. The rule engine evaluates an immutable `DiagnosticInput` object only.
3. Diagnosis does not mutate evidence, observations, quality assessments, shipments, or contract snapshots.
4. Diagnostic runs store the evidence package ID, contract snapshot ID, `PolicyVersionSet`, diagnosis policy version, and input hash.
5. `DiagnosticRunCompleted` is stored in the localized outbox with the approved metadata envelope.

## Phase 4: VerdictIssued And ResponsibilityAttribution

### Goal

Generate immutable verdicts and explicit responsibility attributions from completed diagnostic runs.

### Business Value

Users need an auditable conclusion, not just raw rule results. Verdicts provide the official deterministic outcome and identify the responsible party or `UNKNOWN` when evidence is insufficient.

### Aggregates

- `Verdict`

Owned entities:

- `ResponsibilityAttribution`

### Commands

- `IssueVerdict`

`IssueVerdict` is executed from the completed diagnostic run result. It does not call AI and does not perform new evidence gathering.

### Events

- `ResponsibilityAttributed`
- `VerdictIssued`

### APIs

| Endpoint | Purpose |
| :--- | :--- |
| `GET /api/shipments/{id}/verdicts` | List issued verdicts for a shipment. |
| `GET /api/shipments/{id}/verdicts/latest` | Return the latest issued verdict for a shipment. |
| `GET /api/shipments/{id}/verdicts/{verdictId}` | Return one verdict with attributions, decision trace, and evidence references. |

No separate `POST` endpoint is planned for verdict issuance in Sprint 3. Verdict issuance is part of deterministic diagnostic completion.

### Database Migrations

- `V3_3__diagnosis_verdicts_init.sql`

Planned tables:

- `diagnosis_verdicts`
- `diagnosis_responsibility_attributions`
- `diagnosis_processed_events`

Ownership and immutability:

- Owned exclusively by `diagnosis`.
- No cross-module foreign keys.
- Verdict and attribution rows reject `UPDATE` and `DELETE`.
- `diagnosis_verdicts.diagnostic_run_id` is unique so one verdict is issued per completed diagnostic run.

### Tests

- Unit tests for verdict types, attribution percentage totals, unknown attribution fallback, and decision-trace requirements.
- Integration tests for verdict persistence, attribution immutability, event outbox writes, and duplicate diagnostic-completion handling.
- Integration tests covering duplicate `DiagnosticRunCompleted` delivery and proving the existing verdict is returned without creating a second verdict or attribution set.
- API tests for list, latest, get, tenant isolation, and no-verdict cases.
- ArchUnit tests confirming no AI dependency can modify verdict, attribution, or decision trace.

### Acceptance Criteria

1. Every verdict references exactly one completed diagnostic run.
2. A completed `DiagnosticRun` may produce at most one `Verdict`.
3. Duplicate processing of `DiagnosticRunCompleted` returns the existing verdict and must not create a second verdict or responsibility attribution set.
4. Verdict idempotency is enforced by database uniqueness on `diagnostic_run_id`, `ProcessedEventRepository`, and duplicate-delivery integration tests.
5. Responsibility attributions total 100 percent.
6. Any non-`UNKNOWN` attribution references at least one evidence item and at least one evaluated rule.
7. Insufficient evidence produces an `INCONCLUSIVE` verdict or `UNKNOWN` attribution rather than invented fault.
8. Verdicts and attributions are immutable.
9. `ResponsibilityAttributed` and `VerdictIssued` are stored in the localized outbox with the approved metadata envelope.

## Sprint 3 Event Plan

| Event | Producer | Consumer | Trigger | Required Payload | Correlation Behavior | Causation Behavior | Idempotency Requirements |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `ContractSnapshotCreated` | `contractscompliance` | Future evidence automation; audit relay | Snapshot is created | Snapshot ID, shipment ID, snapshot version, superseded snapshot ID, term summary | Root API command correlation ID | Null for root command | Snapshot version uniqueness prevents duplicate snapshots for the same command. |
| `EvidenceManifestCreated` | `evidence` | Future diagnosis automation; audit relay | Evidence package is sealed | Package ID, shipment ID, package version, manifest checksum, item count | Reuse create-package command correlation ID | Null for root command, or source event ID if event-triggered later | Package version and checksum uniqueness prevent duplicate package creation. |
| `DiagnosticRunCompleted` | `diagnosis` | Verdict issuance inside diagnosis, audit relay | Deterministic diagnosis completes | Run ID, shipment ID, evidence package ID, diagnosis policy version, input hash, result summary | Reuse run command correlation ID | Null for root command | Tenant, evidence package, policy version, and rerun version uniqueness prevent duplicates. |
| `ResponsibilityAttributed` | `diagnosis` | Audit relay; future claims workflow | Verdict attribution is persisted | Verdict ID, run ID, attributed party reference, percentage, evidence references, rule references | Copy from `DiagnosticRunCompleted` | Use `DiagnosticRunCompleted.eventId` | One event per persisted attribution during first verdict issuance. |
| `VerdictIssued` | `diagnosis` | Future claims workflow and evidence package versioning | Immutable verdict is issued | Verdict ID, run ID, shipment ID, verdict type, attribution count, evidence package ID | Copy from `DiagnosticRunCompleted` | Use `DiagnosticRunCompleted.eventId` | One verdict per diagnostic run; duplicate completion delivery returns existing verdict. Enforced by unique `diagnostic_run_id`, `ProcessedEventRepository`, and duplicate-delivery integration tests. |

All events use the ADR-0011 metadata envelope and no `eventStore` field.

## Sprint 3 Testing Strategy

### Unit Tests

- Contract snapshot versioning and immutable terms.
- Evidence manifest checksum determinism.
- Diagnostic input immutability.
- `DIAGNOSIS_POLICY_V1` rule outcomes.
- Responsibility attribution percentage rules.
- Verdict issuance and unknown attribution fallback.

### Integration Tests

- Flyway migrations apply cleanly through `V3_3`.
- Contract snapshot persistence and outbox atomicity.
- Evidence package persistence and manifest immutability.
- Diagnostic run persistence, deterministic rerun handling, and stable `DiagnosticInputHash` across application restarts and database reloads.
- Verdict persistence, attribution immutability, outbox atomicity, and duplicate `DiagnosticRunCompleted` delivery.
- Direct SQL `UPDATE` and `DELETE` attempts fail for immutable Sprint 3 records.

### ArchUnit Tests

- Sprint 3 domains have no Spring, JPA, Hibernate, Jackson, Lombok, servlet, JDBC, or AI dependencies.
- No cross-module infrastructure imports.
- Synchronous cross-module reads use `shared/contracts` only.
- Presentation depends on application views and services, not infrastructure adapters.
- Diagnosis policy code does not depend on repositories, clocks, random APIs, HTTP clients, or AI packages.

### End-To-End Tests

1. Create a shipment using accepted Sprint 1 APIs.
2. Import observations and quality assessment using accepted Sprint 2 APIs.
3. Create a contract snapshot.
4. Create a sealed evidence package.
5. Run diagnosis.
6. Verify deterministic rule evaluations.
7. Verify responsibility attribution and issued verdict.
8. Re-run with the same evidence package and policy version and verify deterministic output.
9. Verify tenant isolation for snapshots, evidence packages, diagnostic runs, and verdicts.
10. Restart the application context, reload the same evidence package from the database, and verify the generated `DiagnosticInputHash` is unchanged.

## Sprint 3 Definition Of Done

Sprint 3 is complete only when all criteria below are satisfied:

1. Java 17 remains the build and runtime target.
2. Flyway applies cleanly from an empty PostgreSQL database through `V3_3`.
3. Contract snapshots are versioned, immutable, and readable through shared contracts.
4. Evidence packages are sealed, immutable, hash-addressed, and reproducible from manifest items.
5. Evidence packages and diagnostic runs record `PolicyVersionSet` with `contractSnapshotVersion`, `qualityPolicyVersion`, `evidenceManifestPolicyVersion`, and `diagnosisPolicyVersion`.
6. Diagnostic runs evaluate immutable input only and produce deterministic output for the same evidence package and policy version.
7. Given the same `EvidencePackage`, the generated `DiagnosticInputHash` is identical across repeated runs, application restarts, and database reloads.
8. Diagnosis performs no repository reads, current-time access, random generation, external service calls, or AI calls during rule evaluation.
9. A completed `DiagnosticRun` produces at most one `Verdict`; duplicate `DiagnosticRunCompleted` processing returns the existing verdict and creates no second attribution set.
10. Verdict idempotency is enforced by unique `diagnostic_run_id`, `ProcessedEventRepository`, and duplicate-delivery integration tests.
11. Verdicts and responsibility attributions are immutable and evidence-backed.
12. Cross-module reads use `shared/contracts`; cross-module writes use events only.
13. All Sprint 3 events use the approved metadata envelope without `eventStore`.
14. Localized outbox writes are atomic with aggregate persistence.
15. Direct database mutation attempts against immutable Sprint 3 records fail.
16. ArchUnit rules verify module boundaries and AI exclusion from diagnosis and verdict generation.
17. Claims workflow, loss impact, AI chatbot, Traccar, real-time IoT, route optimization, predictive analytics, and advanced dashboards are not implemented.

## Known Planning Risks

| Risk | Sprint 3 Control | Future Option |
| :--- | :--- | :--- |
| Contract model could expand into a full contract-management workflow. | Limit Sprint 3 to immutable shipment contract snapshots and compliance terms required by diagnosis. | Add full contract templates and negotiation in a later sprint. |
| Evidence packages can become large. | Store manifest references and hashes first; defer binary package generation and downloads. | Add immutable blob storage and package export workers later. |
| Diagnosis could accidentally depend on live module state. | Force immutable `DiagnosticInput` mapping before rule evaluation and enforce with tests. | Add diagnostic input snapshot export for external audit. |
| Responsibility attribution can overstate certainty. | Require evidence references for every non-`UNKNOWN` attribution and allow `INCONCLUSIVE`. | Add dispute feedback and claims workflow later. |
| Inspection evidence is not implemented yet. | Represent inspection set as an explicit empty reference in the evidence manifest. | Add inspection records in a future sprint without changing manifest semantics. |
