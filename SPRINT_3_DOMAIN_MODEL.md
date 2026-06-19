# Sprint 3 Domain Model

## Status

- **Planning Status:** Draft for review
- **Implementation Plan:** [`SPRINT_3_PLAN.md`](SPRINT_3_PLAN.md)
- **Baseline:** Sprint 2 complete and approved
- **Runtime Constraint:** Java 17

## Scope Rules

Sprint 3 creates the foundation for defensible diagnosis. It does not implement claims workflow, loss impact, AI chatbot, Traccar, real-time IoT, route optimization, predictive analytics, or advanced dashboards.

Diagnosis consumes immutable inputs only. It never updates shipments, observations, quality assessments, contract snapshots, evidence packages, or source contracts. AI has no role in diagnostic execution, responsibility attribution, or verdict issuance.

## Aggregate Summary

| Module | Aggregate Root | Sprint 3 Scope | Purpose |
| :--- | :--- | :--- | :--- |
| `contractscompliance` | `ContractSnapshot` | Implement | Preserves a versioned immutable set of shipment compliance terms used by diagnosis. |
| `evidence` | `EvidencePackage` | Implement foundation | Seals a reproducible evidence manifest with immutable references and hashes. |
| `diagnosis` | `DiagnosticRun` | Implement | Evaluates sealed evidence deterministically under a versioned diagnosis policy. |
| `diagnosis` | `Verdict` | Implement | Issues the immutable diagnostic conclusion and responsibility attributions. |

## Module: `contractscompliance`

### Aggregate: `ContractSnapshot`

#### Aggregate Root

`ContractSnapshot`

The root represents one immutable version of compliance terms for one tenant-owned shipment. It is the only contract form used by Sprint 3 diagnosis.

Owned entities:

- `ContractSnapshotTerm`

#### Invariants

1. A snapshot belongs to exactly one `tenantId` and one `shipmentId`.
2. Shipment existence is validated through a shared query contract before snapshot creation.
3. Participant references are validated through a shared query contract before snapshot creation.
4. A snapshot has a positive monotonically increasing `ContractSnapshotVersion` for the tenant and shipment.
5. A snapshot records `capturedAt` and the actor that created it.
6. A snapshot contains at least one diagnostic term.
7. Temperature range terms require `minimumTemperatureCelsius <= maximumTemperatureCelsius`.
8. Allowed excursion duration terms must be non-negative.
9. Every term has a stable `ContractTermId`, term type, source label, and human-readable description.
10. A snapshot may reference a superseded snapshot, but superseding creates a new snapshot and never mutates the prior one.
11. A captured snapshot is immutable.
12. `ContractSnapshotCreated` is emitted exactly once per captured snapshot.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `CreateContractSnapshot` | External application command | Creates the first immutable snapshot version for a shipment. |
| `SupersedeContractSnapshot` | External application command | Creates a new immutable snapshot version that references the previous snapshot. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `ContractSnapshotCreated` | After a snapshot and all terms are captured | `snapshotId`, `shipmentId`, version, optional superseded snapshot ID, term summary |

The event uses the standard metadata envelope: `eventId`, `eventType`, `eventVersion`, `tenantId`, `actorId`, `aggregateId`, `correlationId`, `causationId`, `occurredAt`, and `recordedAt`.

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `ContractSnapshotId` | Snapshot identifier. |
| `ContractSnapshotVersion` | Positive shipment-scoped version. |
| `ContractTermId` | Stable identifier for one diagnostic term. |
| `ContractTermType` | `TEMPERATURE_RANGE`, `MAX_EXCURSION_DURATION`, `RESPONSIBLE_PARTY_RULE`, or `HANDLING_REQUIREMENT`. |
| `TemperatureRange` | Minimum and maximum allowed Celsius values. |
| `MaxExcursionDuration` | Maximum allowed breach duration before violation. |
| `ResponsiblePartyRule` | Maps breach context to a participant type or explicit `UNKNOWN` fallback. |
| `ContractClauseReference` | Optional source clause label for audit. |
| `SupersededContractSnapshotId` | Optional previous immutable snapshot reference. |
| `CapturedAt` | Platform timestamp for snapshot creation. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `ContractSnapshotRepository` | Save immutable snapshots, enforce version uniqueness, and read snapshots by tenant, shipment, and ID. It exposes no update or delete operations. |
| `ContractSnapshotQueryContract` | Shared read contract returning immutable snapshot data for evidence and diagnosis. |
| `ContractsComplianceOutbox` | Append contract snapshot events in the same transaction as snapshot persistence. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `CreateContractSnapshot` | `CAPTURED` | First immutable version for the shipment. |
| Existing `CAPTURED` snapshot | `SupersedeContractSnapshot` | New `CAPTURED` aggregate | Previous snapshot remains unchanged. |
| `CAPTURED` | Any mutation command | Rejected | Corrections require a new version. |

## Module: `evidence`

### Aggregate: `EvidencePackage`

#### Aggregate Root

`EvidencePackage`

The root represents one sealed evidence manifest for a shipment and diagnostic purpose. Sprint 3 stores the manifest foundation, not generated PDFs or claim packages.

Owned entities:

- `EvidenceManifestItem`

#### Invariants

1. A package belongs to exactly one `tenantId` and one `shipmentId`.
2. Evidence package creation reads source evidence through shared query contracts only.
3. A package references one immutable contract snapshot.
4. A package references immutable shipment lifecycle and custody evidence.
5. A package references immutable observation evidence and import batch references.
6. A package references immutable quality assessment evidence.
7. Inspection evidence is represented as an explicit empty inspection set in Sprint 3.
8. Every manifest item has a source module, reference type, reference ID, optional version, content hash, and captured timestamp.
9. The package checksum is derived deterministically from the ordered manifest items.
10. The package records a `PolicyVersionSet` containing the contract snapshot, quality policy, evidence manifest policy, and diagnosis policy versions used to reproduce later decisions.
11. A sealed package is immutable.
12. Any change to referenced evidence requires a new evidence package version.
13. `EvidenceManifestCreated` is emitted exactly once when the package is sealed.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `CreateEvidencePackage` | External application command | Gathers immutable references and creates a package in `BUILDING` state. |
| `SealEvidenceManifest` | Internal aggregate command | Calculates the deterministic checksum and seals the package. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `EvidenceManifestCreated` | After the package checksum and manifest items are persisted | `packageId`, `shipmentId`, package version, manifest checksum, item count |

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `EvidencePackageId` | Evidence package identifier. |
| `EvidencePackageVersion` | Positive shipment-scoped package version. |
| `EvidenceManifestItemId` | Manifest item identifier. |
| `EvidenceReferenceType` | `SHIPMENT_LIFECYCLE`, `CUSTODY_WINDOW`, `CONTRACT_SNAPSHOT`, `OBSERVATION_SET`, `OBSERVATION_IMPORT_BATCH`, `QUALITY_ASSESSMENT`, `INSPECTION_SET`, or `DIAGNOSTIC_RUN`. |
| `EvidenceSourceModule` | Owning module of the referenced evidence. |
| `EvidenceReferenceId` | Identifier of the referenced immutable record or snapshot. |
| `EvidenceReferenceVersion` | Optional version for versioned references. |
| `EvidenceContentHash` | SHA-256 hash or equivalent approved digest for referenced content. |
| `EvidencePackageChecksum` | Deterministic checksum over all manifest items. |
| `EvidenceManifestPolicyVersion` | Manifest-building policy version, initially `EVIDENCE_MANIFEST_POLICY_V1`. |
| `PolicyVersionSet` | Reproducibility record containing `contractSnapshotVersion`, `qualityPolicyVersion`, `evidenceManifestPolicyVersion`, and `diagnosisPolicyVersion`. |
| `SealedAt` | Platform timestamp when manifest sealing completed. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `EvidencePackageRepository` | Save sealed packages and manifest items; find by tenant, shipment, package ID, and version. It exposes no update or delete operations. |
| `EvidencePackageQueryContract` | Shared read contract returning sealed manifest data for diagnosis. |
| `EvidenceOutbox` | Append evidence events in the same transaction as package persistence. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `CreateEvidencePackage` | `BUILDING` | Source references are collected through shared query contracts. |
| `BUILDING` | `SealEvidenceManifest` | `SEALED` | Allowed only when all required manifest items exist and hashes are valid. |
| `BUILDING` | Technical failure | Rolled back | No partial package is committed. |
| `SEALED` | Any mutation command | Rejected | New evidence requires a new package version. |

## Module: `diagnosis`

### Aggregate: `DiagnosticRun`

#### Aggregate Root

`DiagnosticRun`

The root represents one deterministic evaluation of one sealed evidence package under one diagnosis-policy version.

Owned entities:

- `DiagnosticRuleEvaluation`

#### Invariants

1. A run belongs to exactly one `tenantId`, one `shipmentId`, one `EvidencePackageId`, and one `DiagnosisPolicyVersion`.
2. The sealed evidence package is loaded through `EvidencePackageQueryContract`.
3. Diagnostic input is immutable before rule evaluation begins.
4. The rule engine does not query repositories during evaluation.
5. The rule engine does not call external services during evaluation.
6. The rule engine does not access current time during evaluation.
7. The rule engine does not generate random values during evaluation.
8. The rule engine does not call AI or depend on AI output.
9. The same diagnostic input and policy version produce the same rule evaluations and result summary.
10. Every rule evaluation references the evidence item or contract term supporting the outcome.
11. The run records a `PolicyVersionSet` containing the contract snapshot, quality policy, evidence manifest policy, and diagnosis policy versions used for evaluation.
12. The same evidence package produces the same `DiagnosticInputHash` across repeated runs, application restarts, and database reloads.
13. A completed run is immutable.
14. `DiagnosticRunCompleted` is emitted exactly once after deterministic evaluation completes.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `RunDiagnosis` | External application command | Builds immutable diagnostic input from a sealed evidence package, evaluates `DIAGNOSIS_POLICY_V1`, persists rule evaluations, and completes the run. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `DiagnosticRunCompleted` | Once deterministic evaluation completes | `runId`, `shipmentId`, `evidencePackageId`, policy version, input hash, result summary, rule counts |

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `DiagnosticRunId` | Diagnostic run identifier. |
| `DiagnosisPolicyVersion` | Versioned deterministic rule set, initially `DIAGNOSIS_POLICY_V1`. |
| `PolicyVersionSet` | Reproducibility record containing `contractSnapshotVersion`, `qualityPolicyVersion`, `evidenceManifestPolicyVersion`, and `diagnosisPolicyVersion`. |
| `DiagnosticInput` | Immutable input object assembled before evaluation. |
| `DiagnosticInputHash` | Deterministic digest of the diagnostic input. |
| `DiagnosticRunStatus` | `PENDING` or `COMPLETED`. |
| `DiagnosticResultType` | `NO_BREACH`, `BREACH_DETECTED`, or `INCONCLUSIVE`. |
| `DiagnosticRuleId` | Stable rule identifier. |
| `DiagnosticRuleOutcome` | `PASSED`, `FAILED`, `NOT_APPLICABLE`, or `INCONCLUSIVE`. |
| `DecisionTraceReference` | Evidence item, contract term, custody window, or quality assessment reference supporting a rule. |
| `DataQualityModifier` | Confidence adjustment derived from immutable quality assessment evidence. |
| `CompletedAt` | Platform timestamp recorded after deterministic evaluation, not read by the engine. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `DiagnosticRunRepository` | Save completed immutable runs and rule evaluations; find by tenant, shipment, run ID, evidence package, and policy version. |
| `DiagnosisOutbox` | Append diagnostic events in the same transaction as run persistence. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `RunDiagnosis` | `PENDING` | Created after evidence package access is validated. |
| `PENDING` | Complete deterministic rules | `COMPLETED` | Rule evaluations and event are persisted atomically. |
| `PENDING` | Technical failure | Rolled back | No partial run is committed. |
| `COMPLETED` | Same command with same evidence and policy | No transition | Returns existing deterministic result unless explicit rerun versioning is introduced. |
| `COMPLETED` | Any mutation command | Rejected | Historical runs remain immutable. |

### Aggregate: `Verdict`

#### Aggregate Root

`Verdict`

The root represents the official deterministic conclusion issued from a completed diagnostic run.

Owned entities:

- `ResponsibilityAttribution`

#### Invariants

1. A verdict belongs to exactly one tenant, shipment, diagnostic run, evidence package, and diagnosis-policy version.
2. A verdict is issued only from a completed diagnostic run.
3. One verdict exists per completed diagnostic run.
4. Duplicate processing of `DiagnosticRunCompleted` returns the existing verdict and does not create a second verdict or responsibility attribution set.
5. Verdict idempotency is enforced by database uniqueness on `diagnostic_run_id`, `ProcessedEventRepository`, and duplicate-delivery integration tests.
6. AI output cannot create, change, or enrich the verdict, attribution, or decision trace.
7. Responsibility attribution percentages total exactly 100 percent.
8. Every non-`UNKNOWN` attribution references at least one rule evaluation and one evidence reference.
9. Insufficient evidence produces `INCONCLUSIVE` or `UNKNOWN`; the system must not invent responsibility.
10. A verdict records the contract snapshot and evidence package used by the diagnostic run.
11. A verdict is immutable after issuance.
12. `ResponsibilityAttributed` is emitted once per attribution.
13. `VerdictIssued` is emitted exactly once per verdict.

#### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `IssueVerdict` | Internal application command | Converts a completed diagnostic run result into an immutable verdict and responsibility attribution set. |

#### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `ResponsibilityAttributed` | Once per persisted attribution | `verdictId`, `runId`, attributed party reference, percentage, evidence references, rule references |
| `VerdictIssued` | Once the verdict and attribution set are persisted | `verdictId`, `runId`, `shipmentId`, verdict type, evidence package ID, attribution count |

Both events preserve the correlation ID from `DiagnosticRunCompleted` and use its event ID as their causation ID when verdict issuance is event-driven inside the module.

#### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `VerdictId` | Verdict identifier. |
| `VerdictType` | `NO_BREACH`, `BREACH_ATTRIBUTED`, or `INCONCLUSIVE`. |
| `ResponsibilityAttributionId` | Attribution identifier. |
| `ResponsiblePartyType` | `SUPPLIER`, `CARRIER`, `WAREHOUSE`, `RETAILER_INTERNAL`, `EQUIPMENT`, or `UNKNOWN`. |
| `ResponsiblePartyReference` | Optional participant reference for known responsible parties. |
| `ResponsibilityPercentage` | Decimal percentage from `0.0` to `100.0`. |
| `AttributionConfidence` | Deterministic confidence derived from quality and rule evidence. |
| `AttributionExplanation` | Deterministic explanation generated from rule templates, not AI. |
| `DecisionTrace` | Evidence and rule references proving the attribution. |
| `IssuedAt` | Platform timestamp when the verdict is persisted. |

#### Repositories

| Repository | Responsibility |
| :--- | :--- |
| `VerdictRepository` | Save immutable verdicts and attributions; find latest verdict by tenant and shipment; find by tenant and verdict ID. |
| `DiagnosisOutbox` | Append verdict and attribution events in the same transaction as verdict persistence. |
| `ProcessedEventRepository` | Prevent duplicate verdict issuance if diagnostic-completion delivery is retried; duplicate `DiagnosticRunCompleted` processing returns the existing verdict. |

#### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `IssueVerdict` | `ISSUED` | Allowed only from a completed diagnostic run. Database uniqueness on `diagnostic_run_id` enforces at most one verdict. |
| `ISSUED` | Duplicate diagnostic-completion delivery | No transition | Existing verdict is returned; no second verdict or responsibility attribution set is created. |
| `ISSUED` | Any mutation command | Rejected | Corrections require a new diagnostic run and verdict. |

## Supporting Persistence That Is Not An Aggregate

| Component | Purpose |
| :--- | :--- |
| `ContractsComplianceOutbox` | Persists `ContractSnapshotCreated` in the same transaction as snapshot writes. |
| `EvidenceOutbox` | Persists `EvidenceManifestCreated` in the same transaction as evidence package writes. |
| `DiagnosisOutbox` | Persists `DiagnosticRunCompleted`, `ResponsibilityAttributed`, and `VerdictIssued` in the same transaction as diagnosis writes. |
| `ProcessedEventRepository` | Stores processed event IDs for idempotent internal consumers that issue verdicts or future evidence versions. |

## Cross-Module Contracts

| Contract | Owner | Consumer | Purpose |
| :--- | :--- | :--- | :--- |
| `ShipmentEvidenceQueryContract` | `shipmentcustody` | `contractscompliance`, `evidence`, `diagnosis` | Validate shipment existence and read immutable lifecycle and custody evidence. |
| `ParticipantQueryContract` | `networktrust` | `contractscompliance`, `diagnosis` | Validate participants and participant roles used in contract terms and attributions. |
| `ObservationEvidenceQueryContract` | `observationsinspections` | `evidence`, `diagnosis` | Read immutable observation evidence and import references. |
| `QualityAssessmentQueryContract` | `dataqualitytrust` | `evidence`, `diagnosis` | Read immutable quality assessments and anomaly evidence. |
| `ContractSnapshotQueryContract` | `contractscompliance` | `evidence`, `diagnosis` | Read immutable contract snapshot terms and versions. |
| `EvidencePackageQueryContract` | `evidence` | `diagnosis` | Read sealed evidence package manifests. |

These are query-only contracts. Cross-module writes occur through outbox events only.

## Diagnostic Policy V1

`DIAGNOSIS_POLICY_V1` is deterministic and rule-based.

| Rule | Result |
| :--- | :--- |
| No valid contract snapshot is referenced by the evidence package | Diagnostic result is `INCONCLUSIVE`. |
| Quality assessment confidence is below the configured minimum | Diagnostic result is `INCONCLUSIVE` unless contract rules explicitly allow evaluation with low confidence. |
| Temperature observation exceeds the contract temperature range beyond allowed tolerance | Breach evidence is recorded with observation and contract-term references. |
| Breach occurs inside a known custody window | Responsibility attribution uses the custody holder and supporting custody reference. |
| Breach occurs outside a known custody window | Responsibility attribution falls back to `UNKNOWN`. |
| Observation sequence or evidence quality prevents reliable timing | A rule evaluation records `INCONCLUSIVE` and no known party is blamed. |
| No breach evidence exists | Verdict type is `NO_BREACH`. |

The policy must not read repositories, access current time, generate random values, call external services, or call AI.

## Sprint 3 Domain Completion Criteria

1. Implemented aggregates are framework-free pure Java.
2. Contract snapshots, evidence packages, diagnostic runs, verdicts, and attributions are immutable after terminal state.
3. All Sprint 3 events follow the ADR-0011 metadata envelope and do not include `eventStore`.
4. Cross-module reads use `shared/contracts` only.
5. Cross-module writes use outbox events only.
6. `PolicyVersionSet` is recorded in `EvidencePackage` and `DiagnosticRun` for exact reproduction years later.
7. Evidence package checksums are deterministic for the same manifest item set.
8. Diagnosis is deterministic for the same evidence package and policy version.
9. Given the same `EvidencePackage`, `DiagnosticInputHash` is identical across repeated runs, application restarts, and database reloads.
10. Diagnosis never mutates observations, quality assessments, shipments, contract snapshots, or evidence packages.
11. A completed `DiagnosticRun` produces at most one `Verdict`; duplicate `DiagnosticRunCompleted` processing returns the existing verdict and creates no second attribution set.
12. AI is absent from diagnostic execution, responsibility attribution, and verdict issuance.
13. Claims workflow, loss impact, Traccar, real-time IoT, route optimization, predictive analytics, and advanced dashboards are not added during Sprint 3.
