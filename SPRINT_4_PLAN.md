# Sprint 4 Plan: Deterministic Responsibility Attribution Improvements

## Status

- **Planning Status:** Draft for review
- **Accepted Baseline:** Sprint 3 complete and approved
- **Domain Model:** [`SPRINT_4_DOMAIN_MODEL.md`](SPRINT_4_DOMAIN_MODEL.md)
- **Runtime Stack:** Java 17, Spring Boot 3, PostgreSQL, Flyway
- **Verification Stack:** JUnit 5, Testcontainers, ArchUnit

Sprint 4 improves deterministic responsibility attribution before claims or loss workflows. Sprint 3 behavior and immutable evidence must remain unchanged except for critical bugs discovered during implementation.

## Goal

Improve the diagnosis attribution policy so responsibility is assigned only when breach timing, custody evidence, contract responsibility rules, and evidence references support a deterministic conclusion.

## Scope

### In Scope

- Custody-window-aware responsibility attribution.
- Breach interval detection from immutable observation evidence.
- Contract responsible-party rule matching.
- Attribution confidence calculation.
- Explainable decision trace enrichment.
- Deterministic explanation templates.
- `UNKNOWN` attribution or `INCONCLUSIVE` verdict when evidence is insufficient.
- Diagnosis policy versioning for the improved attribution policy.

### Out Of Scope

- Claims workflow.
- Loss impact.
- AI chatbot.
- Report or PDF generation.
- Traccar.
- Real-time IoT.
- Route optimization.
- Predictive analytics.
- Advanced dashboards.

## Non-Negotiable Rules

1. No AI may assign fault or enrich responsibility attribution.
2. Attribution must remain deterministic.
3. Known-party attribution requires evidence references, custody references, and rule references.
4. If evidence is insufficient, the result must be `UNKNOWN` or `INCONCLUSIVE`.
5. Participant information used for attribution must originate from immutable evidence captured in the sealed `EvidencePackage`.
6. `DiagnosisPolicyV2`, diagnostic input hashing, and verdict issuance must not query `ParticipantQueryContract` or any live participant source.
7. Sprint 1, Sprint 2, and Sprint 3 immutable evidence must not be mutated.
8. Cross-module reads must use `shared/contracts` only.
9. Cross-module writes must use events only.
10. Java 17 must be preserved.
11. Diagnosis policy code must not read repositories, clocks, random APIs, HTTP clients, AI libraries, or external services during evaluation.

## ADR Alignment

| ADR | Sprint 4 Design Response |
| :--- | :--- |
| ADR-0001 No Cross-Module Database Access | Diagnosis continues to load shipment, custody, contract, quality, and evidence data through shared contracts only. |
| ADR-0004 Deterministic Diagnosis | Breach intervals, custody matches, confidence scores, and explanations are derived from immutable diagnostic input. |
| ADR-0005 AI Cannot Assign Fault | Sprint 4 introduces no AI path. All attribution is rule-based and template-generated. |
| ADR-0006 Event-Driven Internal Architecture | No cross-module command calls are introduced. Existing diagnosis events remain the integration surface. |
| ADR-0007 Immutable Evidence Packages | Sprint 4 reads sealed evidence packages only and does not modify package manifests. |
| ADR-0011 Event Metadata Standard | Existing diagnosis events continue to use the approved metadata envelope without `eventStore`. |
| ADR-0012 Transactional Outbox Pattern | Any emitted diagnosis events remain persisted in the localized diagnosis outbox. |
| ADR-0013 Append-Only Observations | Breach timing analysis reads immutable observation evidence only. |
| ADR-0014 Evidence Reproducibility | Attribution output must be reproducible from the sealed evidence package, policy version, and diagnostic input hash. |

## Baseline Constraints

Sprint 4 should reuse Sprint 3 storage and API surfaces where possible:

- `diagnosis_diagnostic_runs`
- `diagnosis_rule_evaluations.decision_trace`
- `diagnosis_responsibility_attributions.evidence_references`
- `diagnosis_responsibility_attributions.rule_references`
- `diagnosis_responsibility_attributions.decision_trace`
- Existing diagnostic run and verdict APIs

Sprint 4 must not assume the Sprint 3 schema can enforce all enriched attribution rules. Current Sprint 3 persistence can store generic evidence, rule, and trace JSON, but it cannot directly enforce that known-party attributions contain custody references, contract-rule references, and confidence breakdown details. A localized `diagnosis` migration is therefore expected unless implementation review proves equivalent database-level enforcement can be achieved with existing columns and constraints.

Enriched `ResponsibilityAttributed` payloads do not require a new event store or a cross-module table. They do require that all payload fields be reconstructible from immutable diagnosis-owned persistence. If custody references, contract-rule references, or confidence breakdowns are not stored in a structured and lossless way today, Sprint 4 must add localized diagnosis persistence for them.

## Shared Contract Plan

Sprint 4 should extend or rely on existing query-only contracts under `shared/contracts`. These contracts must expose immutable snapshots only and must not expose persistence entities.

| Contract | Owner | Sprint 4 Use |
| :--- | :--- | :--- |
| `ShipmentEvidenceQueryContract` | `shipmentcustody` | Provides immutable custody windows and lifecycle references for custody-window matching. |
| `ContractSnapshotQueryContract` | `contractscompliance` | Provides immutable temperature terms and responsible-party rules. |
| `ObservationEvidenceQueryContract` | `observationsinspections` | Provides immutable observation times, values, source references, and import references for breach interval detection. |
| `QualityAssessmentQueryContract` | `dataqualitytrust` | Provides immutable confidence and anomaly evidence used by attribution confidence. |
| `EvidencePackageQueryContract` | `evidence` | Provides sealed manifest references and policy versions for reproducible diagnosis input. |

`ParticipantQueryContract` is not part of Sprint 4 diagnosis execution or verdict issuance. If participant references are validated while creating contract snapshots or custody evidence, that validation happens upstream before evidence is sealed. Diagnosis uses only the participant IDs, participant roles, and responsible-party references already captured in immutable evidence.

## Canonical Sprint 4 Flow

1. A user creates or selects a sealed evidence package whose `PolicyVersionSet` contains the Sprint 4 diagnosis policy version.
2. A user runs diagnosis against that sealed evidence package.
3. Diagnosis loads immutable evidence through `EvidencePackageQueryContract` and other shared contracts only, constrained to references captured in the sealed manifest.
4. Diagnosis verifies that loaded immutable snapshots match the sealed manifest references and content hashes before evaluation.
5. Diagnosis maps the evidence into one immutable `DiagnosticInput`.
6. `DiagnosticInputHashV2` is calculated from the canonical Sprint 4 input.
7. The attribution policy detects temperature breach intervals against contract terms.
8. Each breach interval is matched to custody windows using immutable custody evidence.
9. Matching custody windows are compared with contract responsible-party rules captured in immutable contract evidence.
10. The policy creates attribution candidates only when evidence, custody, and rule references are complete.
11. The policy calculates deterministic confidence and explanation output.
12. If attribution support is incomplete, the verdict follows the Sprint 4 `UNKNOWN` vs `INCONCLUSIVE` decision table.
13. The diagnostic run, verdict, attribution, and outbox events remain immutable.

## UNKNOWN vs INCONCLUSIVE Decision Table

| Condition | Required Outcome |
| :--- | :--- |
| No breach interval exceeds contract terms | `NO_BREACH`; no known party is blamed. |
| Observation timing is missing, contradictory, or cannot support a reliable breach interval | `INCONCLUSIVE`. |
| Quality evidence is below the policy minimum for timing or attribution | `INCONCLUSIVE`. |
| Breach interval exists but no custody window covers the breach | `UNKNOWN` attribution. |
| Breach interval overlaps multiple custody windows and deterministic segmentation is not possible | `INCONCLUSIVE`. |
| Breach interval overlaps multiple custody windows and deterministic segmentation is possible | Known-party attribution for proven segments; residual percentage assigned to `UNKNOWN`. |
| Custody window is known but contract responsible-party rule is missing or does not cover the context | `UNKNOWN` attribution. |
| Contract responsible-party rules conflict for the same proven context | `INCONCLUSIVE`. |
| Known-party attribution support totals less than 100 percent | Known-party percentages for proven support; remaining percentage assigned to `UNKNOWN`. |

## Phase 1: Attribution Policy Version And Immutable Input Contract

### Goal

Define the Sprint 4 attribution policy version and the immutable input structure required for breach timing and custody-aware attribution.

### Business Value

The platform can improve responsibility attribution without changing prior evidence or relying on live mutable state.

### Aggregates Affected

- `DiagnosticRun`
- `Verdict`

No Sprint 1, Sprint 2, or Sprint 3 source evidence aggregates are mutated.

### Commands

- `RunDiagnosis`
- `IssueVerdict`

No new external commands are planned. Existing commands accept or derive the selected diagnosis policy version.

### Events

- `DiagnosticRunCompleted`
- `ResponsibilityAttributed`
- `VerdictIssued`

No new event type is planned. Event payload versions should remain stable unless required fields are added; if required payload fields change, event versioning must be explicit and backward compatible.

### APIs

| Endpoint | Sprint 4 Behavior |
| :--- | :--- |
| `POST /api/shipments/{id}/evidence-packages` | Creates a sealed evidence package whose `PolicyVersionSet` can carry `DIAGNOSIS_POLICY_V2`; participant references used later by diagnosis are captured as immutable shipment custody and contract evidence. |
| `POST /api/shipments/{id}/diagnostic-runs` | Runs diagnosis with the requested Sprint 4 policy version when supplied. |
| `GET /api/shipments/{id}/diagnostic-runs/{runId}` | Returns rule evaluations with enriched deterministic decision traces. |
| `GET /api/shipments/{id}/verdicts/{verdictId}` | Returns attribution confidence, evidence references, custody references, rule references, and explanation text. |

### Database Migrations

Likely required.

The existing `diagnosis_policy_version` columns accept version strings, but Sprint 4 must verify whether persistence can enforce V2 trace requirements. If known-party custody references, contract-rule references, or confidence breakdowns cannot be validated with current constraints, add a localized `diagnosis` migration before implementation is considered complete.

### Tests

- Unit tests for immutable Sprint 4 diagnostic input construction.
- Unit tests proving the same sealed evidence package produces the same `DiagnosticInputHashV2` for the same policy version.
- Unit tests proving `DiagnosticInputHashV2` is stable across repeated runs, JVM restarts, database reloads, and insertion-order changes.
- Unit tests proving sealed-manifest verification fails if a loaded shared-contract snapshot does not match the manifest reference and content hash.
- Tests proving Sprint 3 policy behavior remains available and unchanged.
- ArchUnit tests preserving diagnosis domain purity and shared-contract boundaries.

### Acceptance Criteria

1. Sprint 4 has an explicit diagnosis policy version.
2. The policy receives an immutable input object before evaluation starts.
3. Input construction reads cross-module state through `shared/contracts` only.
4. Input construction does not query `ParticipantQueryContract`; participant IDs and roles come only from sealed evidence.
5. The same evidence package and policy version produce the same `DiagnosticInputHashV2`.
6. `DiagnosticInputHashV2` includes `PolicyVersionSet`, contract-rule inputs, observation inputs, custody-window inputs, breach interval inputs, custody-window matches, confidence inputs, and canonical evidence references.
7. Sprint 3 immutable records are not updated or deleted.
8. Java 17 remains the build and runtime target.

## Phase 2: Breach Timing Analysis

### Goal

Detect deterministic breach intervals from immutable observation evidence and contract temperature terms.

### Business Value

Responsibility cannot be defensible unless the system can explain when the contract breach began, ended, and which observations support that interval.

### Aggregates Affected

- `DiagnosticRun`

The breach interval output is stored as immutable diagnostic rule evaluations and decision trace entries.

### Commands

- `RunDiagnosis`

### Events

- `DiagnosticRunCompleted`

No new event type is planned. The event remains the completion signal; detailed breach interval evidence is available through persisted rule evaluations.

### APIs

| Endpoint | Sprint 4 Behavior |
| :--- | :--- |
| `GET /api/shipments/{id}/diagnostic-runs/{runId}` | Shows breach timing rule evaluations, interval boundaries, source observation references, and contract term references. |

No new API endpoint is planned.

### Database Migrations

None expected for breach interval persistence if interval details are stored as immutable rule-evaluation trace data.

Use `diagnosis_rule_evaluations.decision_trace` for interval trace details.

### Tests

- Unit tests for no breach, single breach interval, multiple breach intervals, boundary equality, and missing observation times.
- Unit tests for max excursion duration.
- Unit tests for unordered observations and quality-anomaly-driven inconclusive timing.
- Determinism tests proving input ordering does not change interval output.
- Integration tests proving rule evaluations are immutable after persistence.

### Acceptance Criteria

1. Temperature observations are evaluated against immutable contract range terms.
2. Breach intervals include start, end, supporting observation references, and contract term references.
3. Max excursion duration is applied deterministically.
4. Missing or unreliable timing evidence produces `INCONCLUSIVE` rather than invented breach timing.
5. No observation, import batch, quality assessment, contract snapshot, or evidence package row is mutated.

## Phase 3: Custody-Window Matching And Contract Rule Application

### Goal

Match breach intervals to custody windows and apply responsible-party contract rules to produce evidence-backed attribution candidates.

### Business Value

Users need responsibility attribution tied to the party that held custody during the breach, not generic or assumed fault.

### Aggregates Affected

- `DiagnosticRun`
- `Verdict`
- `ResponsibilityAttribution`

### Commands

- `RunDiagnosis`
- `IssueVerdict`

### Events

- `DiagnosticRunCompleted`
- `ResponsibilityAttributed`
- `VerdictIssued`

### APIs

| Endpoint | Sprint 4 Behavior |
| :--- | :--- |
| `GET /api/shipments/{id}/diagnostic-runs/{runId}` | Includes custody-match rule evaluations and custody references. |
| `GET /api/shipments/{id}/verdicts/{verdictId}` | Includes known-party attribution only when custody, evidence, and rule references are complete. |
| `GET /api/shipments/{id}/verdicts/latest` | Returns the enriched latest verdict view. |

No new command API is planned.

### Database Migrations

Expected unless current persistence can enforce custody and contract-rule references for known-party attribution.

Current attribution columns support `evidence_references`, `rule_references`, and `decision_trace`, but Sprint 4 requires database-level proof that known-party attribution has custody references and contract responsible-party rule references. The preferred migration is localized to `diagnosis` and either adds first-class immutable JSON columns for custody and contract-rule references or adds strict JSON shape checks over `decision_trace`.

### Tests

- Unit tests for breach fully inside one custody window.
- Unit tests for breach spanning multiple custody windows.
- Unit tests for breach outside any custody window.
- Unit tests for overlapping or ambiguous custody windows.
- Unit tests for responsible-party rule match by party type and participant reference.
- Integration tests for known-party attribution references and tenant isolation.

### Acceptance Criteria

1. A known-party attribution is created only when the breach interval has supporting evidence references.
2. A known-party attribution is created only when custody evidence identifies the responsible custody window.
3. A known-party attribution is created only when a contract responsible-party rule supports that party.
4. Ambiguous custody or missing contract rule evidence produces `UNKNOWN` or `INCONCLUSIVE`.
5. Known-party attribution must not depend on live participant lookup.
6. Multi-party attribution percentages are deterministic and total exactly 100 percent.
7. If known-party attribution totals less than 100 percent, the residual percentage is assigned to `UNKNOWN`.
8. No cross-module writes occur outside events.

## Phase 4: Confidence Calculation And Explanation Templates

### Goal

Calculate deterministic attribution confidence and produce explainable decision traces with template-generated explanations.

### Business Value

The platform must show not only who is responsible, but why the conclusion is reliable enough for operational use.

### Aggregates Affected

- `Verdict`
- `ResponsibilityAttribution`

### Commands

- `IssueVerdict`

### Events

- `ResponsibilityAttributed`
- `VerdictIssued`

### APIs

| Endpoint | Sprint 4 Behavior |
| :--- | :--- |
| `GET /api/shipments/{id}/verdicts/{verdictId}` | Returns deterministic confidence, explanation text, evidence references, custody references, rule references, and trace summary. |
| `GET /api/shipments/{id}/verdicts/latest` | Returns the latest enriched attribution summary. |

### Database Migrations

Expected if confidence breakdown must be persisted or emitted.

Existing `attribution_confidence`, `explanation`, and `decision_trace` columns support the scalar confidence score and explanation text. Sprint 4 must persist enough structured confidence inputs or breakdown data to reproduce enriched `ResponsibilityAttributed` payloads without recomputing from live cross-module state. If that data is not fully represented in immutable decision trace JSON, add localized diagnosis persistence.

### Tests

- Unit tests for confidence factor calculation.
- Unit tests for low quality evidence reducing confidence.
- Unit tests for ambiguous custody reducing confidence or forcing `UNKNOWN`.
- Unit tests for deterministic explanation templates.
- Snapshot-style tests for explanation text stability.
- Golden tests for confidence formula weights, thresholds, precision, scale, and rounding.
- Tests proving explanation generation does not use AI, clocks, random values, or external services.

### Acceptance Criteria

1. Confidence is calculated from deterministic factors only.
2. Confidence is bounded from `0.0` to `1.0`.
3. Confidence formula weights, thresholds, precision, scale, and rounding are fixed for `DIAGNOSIS_POLICY_V2`.
4. Explanation text is generated from approved templates only.
5. Explanation text includes references to breach timing, custody match, and contract rule when known-party attribution is made.
6. `UNKNOWN` explanations state the missing evidence reason without assigning blame.
7. No AI-generated statement is used in verdict, attribution, or decision trace output.

## Phase 5: API Compatibility And End-To-End Verification

### Goal

Verify the improved attribution behavior through existing APIs without introducing claims, loss, report generation, or dashboard features.

### Business Value

Users can inspect improved attribution in the current shipment detail workflow while the backend remains ready for a later claims sprint.

### Aggregates Affected

- `DiagnosticRun`
- `Verdict`
- `ResponsibilityAttribution`

### Commands

- `RunDiagnosis`
- `IssueVerdict`

### Events

- `DiagnosticRunCompleted`
- `ResponsibilityAttributed`
- `VerdictIssued`

### APIs

Existing APIs only:

- `POST /api/shipments/{id}/evidence-packages`
- `GET /api/shipments/{id}/evidence-packages/{packageId}`
- `POST /api/shipments/{id}/diagnostic-runs`
- `GET /api/shipments/{id}/diagnostic-runs`
- `GET /api/shipments/{id}/diagnostic-runs/{runId}`
- `GET /api/shipments/{id}/verdicts`
- `GET /api/shipments/{id}/verdicts/latest`
- `GET /api/shipments/{id}/verdicts/{verdictId}`

### Database Migrations

Expected if Sprint 4 needs database-enforced custody references, contract-rule references, or confidence breakdown persistence.

Any Sprint 4 migration must be localized to `diagnosis`, preserve append-only semantics, avoid cross-module foreign keys, and avoid mutating Sprint 3 records. If no migration is added, implementation must prove existing constraints enforce all known-party custody, evidence, and rule-reference requirements.

### Tests

- Full Sprint 4 backend E2E test from shipment creation through enriched verdict.
- E2E test creating a sealed evidence package with `DIAGNOSIS_POLICY_V2`.
- E2E case for known-party attribution.
- E2E case for `UNKNOWN` attribution due to missing custody evidence.
- E2E case for `INCONCLUSIVE` due to insufficient timing or quality evidence.
- E2E case proving residual responsibility is assigned to `UNKNOWN` when known-party support totals less than 100 percent.
- E2E case proving live participant changes after evidence sealing cannot change repeated verdicts.
- Regression tests proving Sprint 2 observation import and data quality behavior is unchanged.
- Regression tests proving Sprint 3 evidence package, diagnostic input hash, outbox, verdict idempotency, and tenant isolation still pass.
- ArchUnit tests for domain purity, no AI, and shared-contract boundaries.

### Acceptance Criteria

1. Existing Sprint 3 APIs remain compatible.
2. V1 and V2 diagnosis policies coexist and can be exercised through evidence package creation and diagnostic run APIs.
3. Known-party attribution is visible through existing verdict APIs.
4. Decision trace includes evidence, custody, and rule references for known-party attribution.
5. Duplicate `DiagnosticRunCompleted` processing still returns the existing verdict and creates no duplicate attribution set.
6. Tenant isolation remains enforced for diagnostic runs and verdicts.
7. Full backend test suite passes.
8. No claims, loss, AI, report/PDF, Traccar, real-time IoT, route optimization, predictive analytics, or advanced dashboard code is added.

## Sprint 4 Event Plan

| Event | Producer | Consumer | Sprint 4 Behavior | Idempotency Requirements |
| :--- | :--- | :--- | :--- | :--- |
| `DiagnosticRunCompleted` | `diagnosis` | Verdict issuance inside diagnosis; audit relay | Signals that the improved deterministic policy completed. Detailed breach and custody trace remains available through rule evaluations. | Tenant, evidence package, and diagnosis policy version uniqueness prevent duplicate runs for the same policy. |
| `ResponsibilityAttributed` | `diagnosis` | Audit relay; future claims workflow | Carries enriched evidence, custody, contract-rule, confidence-breakdown, and decision-trace references for known or `UNKNOWN` attribution. This requires an explicit event version if the payload expands beyond Sprint 3. | One event per persisted attribution during first verdict issuance. Payload must be reconstructible from immutable diagnosis persistence without live cross-module reads. |
| `VerdictIssued` | `diagnosis` | Audit relay; future claims workflow | Carries the immutable verdict produced by the Sprint 4 policy. | One verdict per diagnostic run; duplicate completion delivery returns the existing verdict. |

All events use the ADR-0011 metadata envelope and no `eventStore` field.

## Sprint 4 Testing Strategy

### Unit Tests

- Breach interval detection.
- Custody-window matching.
- Contract responsible-party rule matching.
- Attribution confidence calculation.
- Explanation template generation.
- `UNKNOWN` and `INCONCLUSIVE` fallback behavior.
- Determinism for ordering, repeated evaluation, and equivalent immutable input.
- `DiagnosticInputHashV2` canonical ordering for evidence references, contract-rule inputs, observation inputs, quality inputs, breach intervals, custody matches, and confidence inputs.
- Proof that `DiagnosisPolicyV2` does not depend on `ParticipantQueryContract`, repositories, clocks, random APIs, HTTP clients, AI libraries, or external services.

### Integration Tests

- Diagnostic run persistence with enriched rule traces.
- Verdict persistence with known-party and `UNKNOWN` attributions.
- Persistence tests proving known-party attributions cannot be stored without custody references and contract-rule references.
- Persistence tests proving confidence breakdown or equivalent trace data is stored losslessly for enriched event payload reconstruction.
- Immutable row enforcement for diagnostic runs, rule evaluations, verdicts, and attributions.
- Outbox atomicity for diagnosis events.
- Duplicate `DiagnosticRunCompleted` handling.
- Tenant isolation.
- Event metadata and payload-version tests for enriched `ResponsibilityAttributed`.

### ArchUnit Tests

- Diagnosis domain remains framework-free.
- Diagnosis policy has no repositories, clocks, random APIs, HTTP clients, AI libraries, or external services.
- Diagnosis policy and verdict issuance do not import or call `ParticipantQueryContract`.
- Cross-module reads use `shared/contracts` only.
- No module imports another module's infrastructure package.

### End-To-End Tests

1. Create or use a tenant-owned shipment.
2. Import observations and produce quality assessment.
3. Create a contract snapshot containing temperature and responsible-party terms.
4. Create a sealed evidence package.
5. Run Sprint 4 diagnosis.
6. Verify sealed-manifest references and content hashes are honored during input assembly.
7. Verify `DiagnosticInputHashV2` is stable across repeated runs, JVM restarts, database reloads, and insertion-order changes.
8. Verify breach interval detection.
9. Verify custody-window matching.
10. Verify known-party attribution when evidence is complete.
11. Verify residual responsibility is assigned to `UNKNOWN`.
12. Verify `UNKNOWN` or `INCONCLUSIVE` when evidence is incomplete.
13. Verify live participant changes after evidence sealing cannot alter repeated verdicts.
14. Verify duplicate completion delivery returns the existing verdict.
15. Verify tenant isolation.

## Sprint 4 Definition Of Done

Sprint 4 is complete only when all criteria below are satisfied:

1. Java 17 remains the build and runtime target.
2. Sprint 1, Sprint 2, and Sprint 3 immutable evidence is not mutated.
3. Cross-module reads use `shared/contracts` only.
4. Cross-module writes use events only.
5. `DiagnosisPolicyV2` and verdict issuance do not query `ParticipantQueryContract`; participant data used for attribution comes only from sealed immutable evidence.
6. Sealed-manifest references and content hashes are verified before V2 diagnosis evaluation.
7. V1 and V2 policy coexistence is tested through evidence package creation and diagnostic run APIs.
8. `DiagnosticInputHashV2` reproducibility is proven across repeated runs, JVM restarts, database reloads, and insertion-order changes.
9. Live participant changes after evidence sealing cannot alter repeated verdicts.
10. No AI assigns, changes, or enriches responsibility.
11. Breach intervals are deterministic and evidence-backed.
12. Custody-window matching is deterministic, explainable, and evidence-backed.
13. Known-party attribution requires evidence references, custody references, and rule references.
14. If known-party attribution totals less than 100 percent, residual responsibility is assigned to `UNKNOWN`.
15. Insufficient evidence follows the `UNKNOWN` vs `INCONCLUSIVE` decision table.
16. Attribution confidence is deterministic, bounded, and generated from a fixed V2 formula.
17. Explanation text is generated from deterministic templates.
18. Existing Sprint 3 APIs remain compatible unless a reviewed versioned change is explicitly approved.
19. Existing verdict idempotency and tenant isolation remain intact.
20. Full backend test suite and architecture tests pass.
21. Claims workflow, loss impact, AI chatbot, report/PDF generation, Traccar, real-time IoT, route optimization, predictive analytics, and advanced dashboards are not implemented.

## Known Planning Risks

| Risk | Sprint 4 Control | Future Option |
| :--- | :--- | :--- |
| Breach interval interpolation can overstate precision. | Use conservative interval rules and mark uncertain timing as `INCONCLUSIVE`. | Add richer sensor sampling policy later. |
| Custody windows may overlap or have gaps. | Treat ambiguous windows as `UNKNOWN` unless deterministic precedence exists in immutable evidence. | Add operational workflow for correcting future custody capture. |
| Contract responsible-party rules may be incomplete. | Known-party attribution requires explicit rule support; otherwise use `UNKNOWN`. | Add richer contract authoring later. |
| Confidence scores can look subjective. | Keep a fixed formula with named deterministic factors and tests. | Add policy documentation and calibration only after claims workflow is designed. |
| API consumers may expect Sprint 3 response shapes. | Preserve existing fields and add optional enriched trace data only where compatible. | Introduce versioned API views if needed later. |
