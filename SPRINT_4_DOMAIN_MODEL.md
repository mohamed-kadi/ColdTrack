# Sprint 4 Domain Model

## Status

- **Planning Status:** Draft for review
- **Implementation Plan:** [`SPRINT_4_PLAN.md`](SPRINT_4_PLAN.md)
- **Baseline:** Sprint 3 complete and approved
- **Runtime Constraint:** Java 17

## Scope Rules

Sprint 4 improves deterministic responsibility attribution inside the existing diagnosis capability. It does not implement claims workflow, loss impact, AI chatbot, report/PDF generation, Traccar, real-time IoT, route optimization, predictive analytics, or advanced dashboards.

Diagnosis consumes immutable inputs only. It never updates shipments, observations, quality assessments, contract snapshots, evidence packages, diagnostic runs, or prior verdicts. New diagnostic runs and verdicts are append-only records.

AI has no role in breach detection, custody matching, responsibility attribution, confidence calculation, explanation generation, or verdict issuance.

Participant information used by diagnosis must be present in immutable evidence captured by the sealed `EvidencePackage`. `DiagnosisPolicyV2`, diagnostic input hashing, and verdict issuance must not query `ParticipantQueryContract` or any live participant source.

## Aggregate Summary

| Module | Aggregate Root | Sprint 4 Scope | Purpose |
| :--- | :--- | :--- | :--- |
| `diagnosis` | `DiagnosticRun` | Extend policy behavior | Records deterministic breach timing, custody-match, and attribution-support rule evaluations. |
| `diagnosis` | `Verdict` | Extend attribution behavior | Issues deterministic responsibility attribution with confidence and enriched decision trace. |
| `evidence` | `EvidencePackage` | Read only | Supplies sealed immutable evidence manifests. No Sprint 4 mutation. |
| `contractscompliance` | `ContractSnapshot` | Read only | Supplies immutable temperature and responsible-party terms. No Sprint 4 mutation. |
| `shipmentcustody` | `Shipment` | Read only | Supplies immutable custody windows through shared contracts. No Sprint 4 mutation. |
| `observationsinspections` | `ObservationStream` | Read only | Supplies immutable observation evidence. No Sprint 4 mutation. |
| `dataqualitytrust` | `QualityAssessment` | Read only | Supplies immutable confidence and anomaly evidence. No Sprint 4 mutation. |

## Module: `diagnosis`

### Policy Version: `DIAGNOSIS_POLICY_V2`

`DIAGNOSIS_POLICY_V2` is the planned Sprint 4 policy version. It keeps deterministic breach detection from Sprint 3 and adds custody-window-aware attribution, confidence calculation, and enriched decision traces.

Policy execution constraints:

1. The policy receives a fully assembled immutable `DiagnosticInput`.
2. The policy does not query repositories.
3. The policy does not access current time.
4. The policy does not generate random values.
5. The policy does not call HTTP clients, external services, AI libraries, or platform services.
6. The policy does not query `ParticipantQueryContract`.
7. The same input and policy version produce the same breach intervals, custody matches, confidence scores, explanations, rule evaluations, verdict type, and responsibility attributions.

## Aggregate: `DiagnosticRun`

### Aggregate Root

`DiagnosticRun`

The root represents one deterministic evaluation of one sealed evidence package under one diagnosis policy version. Sprint 4 extends what the policy records in rule evaluations; it does not change the append-only nature of the run.

Owned entities:

- `DiagnosticRuleEvaluation`

### Sprint 4 Invariants

1. A run belongs to exactly one `tenantId`, one `shipmentId`, one `EvidencePackageId`, and one `DiagnosisPolicyVersion`.
2. A run references exactly one sealed evidence package.
3. The evidence package is read through `EvidencePackageQueryContract`.
4. Shipment custody evidence is read through `ShipmentEvidenceQueryContract`.
5. Contract terms are read through `ContractSnapshotQueryContract`.
6. Observation evidence is read through `ObservationEvidenceQueryContract`.
7. Quality evidence is read through `QualityAssessmentQueryContract`.
8. The policy evaluates an immutable `DiagnosticInput`.
9. Input assembly verifies that every loaded shared-contract snapshot matches a sealed manifest reference and content hash before policy evaluation.
10. Participant IDs, participant roles, and responsible-party references used by attribution come only from sealed custody and contract evidence.
11. `DiagnosticInputHashV2` is calculated from the canonical Sprint 4 input before evaluation.
12. Breach interval detection is deterministic for the same observations and contract terms.
13. Breach interval output records observation references and contract term references.
14. Custody matching is deterministic for the same breach intervals and custody windows.
15. Custody matching output records custody window references.
16. If timing evidence is insufficient, affected timing rules are `INCONCLUSIVE`.
17. If custody evidence is missing, overlapping, or ambiguous, affected attribution support follows the Sprint 4 `UNKNOWN` vs `INCONCLUSIVE` decision table.
18. A completed diagnostic run is immutable.
19. `DiagnosticRunCompleted` is emitted exactly once for the first completed run for a tenant, evidence package, and policy version.

### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `RunDiagnosis` | External application command | Builds immutable diagnostic input, evaluates `DIAGNOSIS_POLICY_V2`, records enriched rule evaluations, and completes the run. |

No command mutates existing evidence or prior diagnostic runs.

### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `DiagnosticRunCompleted` | Once deterministic evaluation completes | `runId`, `shipmentId`, `evidencePackageId`, diagnosis policy version, input hash, result summary, rule count |

Detailed breach interval and custody-match evidence is available through immutable rule evaluations. The completion event is the trigger for verdict issuance, not the evidence store for the full trace.

### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `DiagnosisPolicyVersion` | Versioned deterministic rule set. Sprint 4 introduces `DIAGNOSIS_POLICY_V2`. |
| `DiagnosticInput` | Immutable input assembled from sealed evidence and shared contract snapshots. |
| `DiagnosticInputHashV2` | Deterministic digest of the immutable Sprint 4 input, derived outputs needed for attribution, and `PolicyVersionSet`. |
| `BreachInterval` | Time-bounded period where observation evidence violates contract temperature terms. |
| `BreachIntervalBoundary` | Start or end boundary with precision classification and supporting observation references. |
| `BreachSeverity` | Deterministic severity classification derived from temperature delta and duration. |
| `CustodyWindowMatch` | Match between a breach interval and custody window evidence. |
| `CustodyMatchStatus` | `MATCHED`, `MULTIPLE_MATCHES`, `NO_MATCH`, or `AMBIGUOUS`. |
| `ResponsiblePartyRuleMatch` | Match between custody context and immutable contract responsible-party rule. |
| `AttributionSupport` | Evidence bundle proving a candidate attribution has evidence, custody, and rule support. |
| `UnknownAttributionReason` | Stable reason code explaining why responsibility cannot be assigned to a known party. |
| `DiagnosticDecisionTrace` | Ordered trace references supporting rule outcomes. |

## DiagnosticInputHash V2

`DiagnosticInputHashV2` uses canonical format version `DIAGNOSTIC_INPUT_CANONICAL_V2`.

The hash input must include:

- `PolicyVersionSet`.
- Evidence package ID, version, manifest checksum, manifest item count, and sealed timestamp.
- Canonical manifest evidence references.
- Contract-rule inputs, including temperature terms, max excursion terms, responsible-party rules, clause references, term IDs, snapshot ID, and snapshot version.
- Observation inputs, including observation IDs, import references, source references, occurred timestamps, recorded timestamps, and normalized temperature values.
- Quality and confidence inputs, including quality policy version, confidence score, penalties, anomaly IDs, anomaly types, affected references, and gap windows.
- Custody-window inputs, including custody window IDs, participant IDs, participant roles, custody type, start time, and end time.
- Breach intervals derived by the V2 policy before attribution.
- Custody-window matches derived by the V2 policy.
- Contract responsible-party rule matches derived by the V2 policy.
- Confidence factor inputs and deterministic confidence breakdown values.

Canonical ordering requirements:

1. Manifest references are ordered by source module, reference type, reference version, reference ID, and content hash.
2. Contract terms are ordered by snapshot version, term type, term ID, clause reference, and source label.
3. Observations are ordered by occurred timestamp, source reference, observation ID, and import row ID.
4. Quality anomalies are ordered by anomaly type, affected reference, gap start, gap end, and anomaly ID.
5. Custody windows are ordered by start time, end time, custody window ID, and participant ID.
6. Breach intervals are ordered by start time, end time, interval ID, and supporting observation IDs.
7. Custody matches are ordered by breach interval ID, custody window ID, overlap start, overlap end, and match status.
8. Responsible-party rule matches are ordered by custody match reference, contract term ID, responsible party type, and responsible participant ID.
9. Confidence factors are ordered by stable factor key.
10. Null values, decimals, instants, UUIDs, enum names, and durations must use one documented canonical string representation.

Reproducibility requirements:

1. The same sealed evidence package and policy version produce the same `DiagnosticInputHashV2` across repeated runs.
2. The same sealed evidence package and policy version produce the same `DiagnosticInputHashV2` across JVM restarts.
3. The same sealed evidence package and policy version produce the same `DiagnosticInputHashV2` after database reload.
4. The same sealed evidence package and policy version produce the same `DiagnosticInputHashV2` regardless of database insertion order or shared-contract return order.
5. A mismatch between loaded shared-contract data and sealed manifest hashes rejects input assembly before policy evaluation.

### Rule Evaluation Types

Sprint 4 rule evaluations should use stable rule IDs. Planned rule groups:

| Rule Group | Purpose | Possible Outcomes |
| :--- | :--- | :--- |
| `TEMPERATURE_RANGE_EVALUATION` | Compare observations to contract temperature range. | `PASSED`, `FAILED`, `INCONCLUSIVE` |
| `BREACH_INTERVAL_DETECTION` | Convert violating observations into deterministic breach intervals. | `PASSED`, `FAILED`, `INCONCLUSIVE` |
| `MAX_EXCURSION_DURATION_EVALUATION` | Compare breach duration to allowed excursion duration. | `PASSED`, `FAILED`, `INCONCLUSIVE` |
| `CUSTODY_WINDOW_MATCHING` | Match breach intervals to custody windows. | `PASSED`, `FAILED`, `INCONCLUSIVE` |
| `RESPONSIBLE_PARTY_RULE_MATCHING` | Match custody context to contract responsible-party terms. | `PASSED`, `FAILED`, `INCONCLUSIVE` |
| `ATTRIBUTION_SUPPORT_VALIDATION` | Verify known-party attribution has evidence, custody, and rule references. | `PASSED`, `FAILED`, `INCONCLUSIVE` |

### State Transitions

| Current State | Command | Next State | Notes |
| :--- | :--- | :--- | :--- |
| None | `RunDiagnosis` | `PENDING` | Created after evidence package access is validated. |
| `PENDING` | Complete deterministic policy evaluation | `COMPLETED` | Rule evaluations and completion event are persisted atomically. |
| `PENDING` | Technical failure | Rolled back | No partial run is committed. |
| `COMPLETED` | Same command with same evidence and policy | No transition | Existing deterministic result is returned. |
| `COMPLETED` | Any mutation command | Rejected | Historical diagnostic runs remain immutable. |

## Aggregate: `Verdict`

### Aggregate Root

`Verdict`

The root represents the official deterministic conclusion issued from a completed diagnostic run. Sprint 4 enriches attribution decisions but preserves one immutable verdict per completed diagnostic run.

Owned entities:

- `ResponsibilityAttribution`

### Sprint 4 Invariants

1. A verdict belongs to exactly one tenant, shipment, diagnostic run, evidence package, and diagnosis policy version.
2. A verdict is issued only from a completed diagnostic run.
3. One verdict exists per completed diagnostic run.
4. Duplicate processing of `DiagnosticRunCompleted` returns the existing verdict and creates no second attribution set.
5. Known-party attribution requires at least one evidence reference.
6. Known-party attribution requires at least one custody reference.
7. Known-party attribution requires at least one rule reference.
8. Known-party attribution requires deterministic contract responsible-party rule support.
9. If breach evidence exists but attribution evidence is incomplete, responsibility is assigned to `UNKNOWN` or the verdict is `INCONCLUSIVE`.
10. If no breach evidence exists, no known party is blamed.
11. Responsibility attribution percentages total exactly 100 percent.
12. If known-party attribution totals less than 100 percent, the residual percentage is assigned to `UNKNOWN`.
13. Multi-party percentages are calculated deterministically from supported breach interval duration or another approved deterministic weighting rule.
14. Attribution confidence is deterministic and bounded from `0.0` to `1.0`.
15. Explanation text is generated from approved templates only.
16. Live participant changes after evidence sealing cannot change verdict issuance or repeated verdict reads.
17. AI output cannot create, change, or enrich a verdict, attribution, confidence score, explanation, or decision trace.
18. A verdict and its attributions are immutable after issuance.
19. `ResponsibilityAttributed` is emitted once per persisted attribution.
20. `VerdictIssued` is emitted exactly once per verdict.

### Commands

| Command | Type | Effect |
| :--- | :--- | :--- |
| `IssueVerdict` | Internal application command | Converts completed Sprint 4 diagnostic run output into an immutable verdict and responsibility attribution set. |

`IssueVerdict` may read the completed diagnostic run through the diagnosis repository. It must not gather new cross-module evidence. All cross-module evidence must already be represented in the diagnostic input and rule evaluations.

### Events

| Event | When Emitted | Required Payload |
| :--- | :--- | :--- |
| `ResponsibilityAttributed` | Once per persisted attribution | `verdictId`, `runId`, party type, optional party reference, percentage, confidence, evidence references, custody references, contract-rule references, confidence breakdown, decision trace |
| `VerdictIssued` | Once the verdict and attribution set are persisted | `verdictId`, `runId`, `shipmentId`, verdict type, evidence package ID, attribution count |

Both events preserve correlation from `DiagnosticRunCompleted` and use the triggering event ID as causation when verdict issuance is event-driven. Expanding `ResponsibilityAttributed` beyond the Sprint 3 payload requires an explicit event version.

### Value Objects

| Value Object | Purpose |
| :--- | :--- |
| `VerdictType` | `NO_BREACH`, `BREACH_ATTRIBUTED`, or `INCONCLUSIVE`. |
| `ResponsibilityAttribution` | Immutable attribution assigned to a known party or `UNKNOWN`. |
| `ResponsiblePartyType` | `SUPPLIER`, `CARRIER`, `WAREHOUSE`, `RETAILER_INTERNAL`, `EQUIPMENT`, or `UNKNOWN`. |
| `ResponsiblePartyReference` | Optional participant reference for known responsible parties. |
| `ResponsibilityPercentage` | Decimal percentage from `0.0` to `100.0`. |
| `AttributionConfidence` | Deterministic confidence score from `0.0` to `1.0`. |
| `AttributionConfidenceBreakdown` | Named deterministic factors used to calculate confidence. |
| `AttributionExplanation` | Template-generated human explanation. |
| `DecisionTrace` | Evidence, custody, contract rule, and diagnostic rule references supporting the attribution. |
| `AttributionCandidate` | Internal candidate produced before final attribution validation. |
| `AttributionEvidenceBundle` | Required reference set for known-party attribution. |

## Breach Interval Detection

### Inputs

- Immutable observation timestamps and temperature values.
- Contract temperature range terms.
- Max excursion duration terms.
- Quality assessment confidence and anomaly references.

### Output

`BreachInterval` records:

- `intervalId`
- `startAt`
- `endAt`
- boundary precision
- observed minimum or maximum temperature
- duration
- supporting observation references
- contract temperature term reference
- max excursion term reference when applicable
- quality assessment references when timing confidence is affected

### Rules

1. Observations are ordered deterministically by occurred time, source reference, and stable observation ID.
2. Boundary equality with contract limits is not a breach unless the approved policy explicitly says otherwise.
3. Missing timestamps produce an `INCONCLUSIVE` timing rule.
4. Unordered input data is normalized by deterministic ordering, but quality anomalies can reduce confidence.
5. Gaps that prevent reliable interval boundaries produce `INCONCLUSIVE` or conservative `UNKNOWN` attribution.
6. Max excursion duration is applied to the computed interval duration.
7. Breach interval output must be reproducible from the same diagnostic input.

## Custody-Window Matching

### Inputs

- `BreachInterval`
- Immutable custody windows from `ShipmentEvidenceQueryContract`
- Custody transfer references
- Shipment lifecycle references

### Output

`CustodyWindowMatch` records:

- breach interval reference
- custody window reference
- participant reference, when known
- participant role or responsible party type
- match status
- overlap duration
- ambiguity reason, when applicable

### Rules

1. A breach interval fully contained in exactly one custody window can support known-party attribution.
2. A breach interval spanning multiple custody windows can produce deterministic multi-party attribution only when each segment has complete evidence support.
3. A breach interval outside custody windows produces `UNKNOWN`.
4. Overlapping custody windows with no deterministic precedence produce `UNKNOWN` or `INCONCLUSIVE`.
5. Missing custody participant references produce `UNKNOWN`.
6. Custody matching never mutates shipment or custody records.

## UNKNOWN vs INCONCLUSIVE Decision Table

| Condition | Required Outcome |
| :--- | :--- |
| No breach interval exceeds contract terms | `NO_BREACH`; no known party is blamed. |
| Observation timing is missing, contradictory, or cannot support a reliable breach interval | `INCONCLUSIVE`. |
| Quality evidence is below the V2 minimum for breach timing or attribution | `INCONCLUSIVE`. |
| Breach interval exists but no custody window covers the breach | `UNKNOWN` attribution. |
| Breach interval overlaps multiple custody windows and deterministic segmentation is not possible | `INCONCLUSIVE`. |
| Breach interval overlaps multiple custody windows and deterministic segmentation is possible | Known-party attribution for proven segments; residual percentage assigned to `UNKNOWN`. |
| Custody window is known but no contract responsible-party rule covers the context | `UNKNOWN` attribution. |
| Contract responsible-party rules conflict for the same proven context | `INCONCLUSIVE`. |
| Known-party attribution support totals less than 100 percent | Known-party percentages for proven support; remaining percentage assigned to `UNKNOWN`. |
| Participant information is absent from sealed custody or contract evidence | `UNKNOWN`; diagnosis must not query live participant data. |

## Contract Responsible-Party Rule Matching

### Inputs

- `CustodyWindowMatch`
- Immutable `RESPONSIBLE_PARTY_RULE` terms.
- Contract clause references.

### Output

`ResponsiblePartyRuleMatch` records:

- custody match reference
- contract term reference
- responsible party type
- optional responsible participant reference
- match status
- rule explanation code

### Rules

1. Known-party attribution requires a matching contract responsible-party rule.
2. If a responsible-party rule points to a known participant, that participant reference must already be present in immutable contract evidence and must match immutable custody evidence where applicable.
3. Diagnosis must not validate responsible participants through `ParticipantQueryContract`.
4. If rules conflict, the affected attribution is `UNKNOWN` or the verdict is `INCONCLUSIVE` according to the decision table.
5. If no responsible-party rule exists for the custody context, attribution is `UNKNOWN`.
6. Contract snapshots are immutable and are never updated by diagnosis.

## Attribution Confidence Calculation

`AttributionConfidence` is a deterministic score from `0.0` to `1.0`.

Planned factors:

| Factor | Source | Effect |
| :--- | :--- | :--- |
| Evidence quality | `QualityAssessmentSnapshot` | Low confidence reduces attribution confidence or forces `INCONCLUSIVE`. |
| Timing precision | `BreachIntervalBoundary` | Precise boundaries increase confidence; inferred or uncertain boundaries reduce confidence. |
| Custody match quality | `CustodyWindowMatch` | Exact single-window match increases confidence; ambiguous match forces `UNKNOWN` or `INCONCLUSIVE`. |
| Contract rule specificity | `ResponsiblePartyRuleMatch` | Explicit participant rule increases confidence; generic party-type rule is lower confidence. |
| Observation density | Observation evidence | Sparse observations reduce confidence. |
| Conflict penalty | Diagnostic rule evaluations | Conflicting evidence reduces confidence or forces `INCONCLUSIVE`. |

Rules:

1. The formula must be fixed for a policy version.
2. The same factors must produce the same score.
3. Factor weights, minimum thresholds, decimal scale, precision, and rounding mode are fixed for `DIAGNOSIS_POLICY_V2`.
4. `UNKNOWN` attribution may have confidence in the unknown conclusion, but not in fault assigned to a known party.
5. Confidence calculation cannot use current time, random values, external services, or AI.

## Explanation Templates

Explanations are generated from deterministic templates.

Template categories:

| Template | Use |
| :--- | :--- |
| `NO_BREACH_TEMPLATE` | No breach interval exceeded contract terms. |
| `KNOWN_PARTY_BREACH_TEMPLATE` | Breach interval, custody window, and contract rule identify a known party. |
| `MULTI_PARTY_BREACH_TEMPLATE` | Multiple supported custody windows produce deterministic split attribution. |
| `UNKNOWN_MISSING_CUSTODY_TEMPLATE` | Breach exists but custody evidence is missing or ambiguous. |
| `UNKNOWN_MISSING_RULE_TEMPLATE` | Breach and custody exist but no contract rule supports known-party attribution. |
| `INCONCLUSIVE_TIMING_TEMPLATE` | Observation timing or quality prevents reliable breach timing. |
| `INCONCLUSIVE_QUALITY_TEMPLATE` | Quality evidence is below the minimum threshold for attribution. |

Rules:

1. Templates contain no AI-generated text.
2. Templates reference stable evidence, custody, and rule identifiers.
3. Known-party explanations must cite breach timing, custody match, and contract responsible-party rule.
4. `UNKNOWN` explanations must identify the missing evidence reason without assigning blame.
5. Template output must be stable for the same input and policy version.

## Cross-Module Contracts

| Contract | Owner | Consumer | Sprint 4 Purpose |
| :--- | :--- | :--- | :--- |
| `ShipmentEvidenceQueryContract` | `shipmentcustody` | `diagnosis` | Read immutable custody windows and lifecycle references. |
| `ObservationEvidenceQueryContract` | `observationsinspections` | `diagnosis` | Read immutable observation evidence for breach timing. |
| `QualityAssessmentQueryContract` | `dataqualitytrust` | `diagnosis` | Read immutable quality and anomaly evidence for confidence and inconclusive decisions. |
| `ContractSnapshotQueryContract` | `contractscompliance` | `diagnosis` | Read immutable temperature and responsible-party terms. |
| `EvidencePackageQueryContract` | `evidence` | `diagnosis` | Read sealed evidence package manifests and policy versions. |

These are query-only contracts. Cross-module writes occur through outbox events only.

`ParticipantQueryContract` is intentionally excluded from Sprint 4 diagnosis execution and verdict issuance. Participant identity used by attribution must be captured as immutable custody-window and contract-rule evidence before the evidence package is sealed.

## Persistence Expectations

Sprint 4 should reuse existing Sprint 3 diagnosis persistence where it can preserve and enforce the enriched attribution model. Reuse is not sufficient if known-party custody references, contract-rule references, confidence breakdowns, or enriched event payload reconstruction cannot be enforced from immutable diagnosis-owned data.

Existing fields expected to carry Sprint 4 output:

- `diagnosis_diagnostic_runs.diagnosis_policy_version`
- `diagnosis_rule_evaluations.decision_trace`
- `diagnosis_rule_evaluations.explanation`
- `diagnosis_responsibility_attributions.attribution_confidence`
- `diagnosis_responsibility_attributions.explanation`
- `diagnosis_responsibility_attributions.evidence_references`
- `diagnosis_responsibility_attributions.rule_references`
- `diagnosis_responsibility_attributions.decision_trace`

Migration assessment:

| Requirement | Migration Decision |
| :--- | :--- |
| Enforce custody references for known-party attribution | Required unless a strict JSON shape constraint over existing `decision_trace` can prove at least one custody reference exists. Current Sprint 3 constraints do not enforce this. |
| Enforce contract responsible-party rule references separately from generic rule references | Required unless existing `rule_references` are constrained to distinguish contract rules from diagnostic rule IDs. Current Sprint 3 constraints do not enforce this. |
| Persist confidence breakdown for enriched `ResponsibilityAttributed` payloads | Required if the breakdown is emitted or displayed and cannot be losslessly reconstructed from immutable diagnosis-owned trace data. |
| Store breach intervals and custody matches | No first-class table is required if immutable rule-evaluation trace JSON stores them with enforced shape and reproducibility tests. |
| Add a new event store or cross-module table | Not required and not allowed. |

If a migration is required, it must:

1. Be localized to the `diagnosis` module.
2. Preserve append-only semantics.
3. Avoid cross-module foreign keys.
4. Avoid mutating Sprint 3 records.
5. Preserve verdict idempotency.

## Sprint 4 Domain Completion Criteria

1. Java 17 remains the runtime and build target.
2. Sprint 4 attribution is deterministic for the same diagnostic input and policy version.
3. Sealed-manifest references and content hashes are verified before V2 policy evaluation.
4. `DiagnosticInputHashV2` is reproducible across repeated runs, JVM restarts, database reloads, and insertion-order changes.
5. Live participant changes after evidence sealing cannot alter repeated verdicts.
6. V1 and V2 policy coexistence is tested through evidence package creation and diagnostic run APIs.
7. Breach interval detection is evidence-backed.
8. Custody-window matching is evidence-backed and explainable.
9. Contract responsible-party rule matching is evidence-backed.
10. Known-party attribution requires evidence references, custody references, and rule references.
11. Known-party attribution residuals are assigned to `UNKNOWN`.
12. Insufficient evidence follows the Sprint 4 `UNKNOWN` vs `INCONCLUSIVE` decision table.
13. Attribution confidence is deterministic, bounded, and calculated from the fixed V2 formula.
14. Explanation text is generated from templates only.
15. No AI assigns, modifies, or enriches responsibility attribution.
16. `DiagnosisPolicyV2` and verdict issuance do not query `ParticipantQueryContract`.
17. Diagnosis does not mutate shipments, observations, quality assessments, contract snapshots, evidence packages, diagnostic runs, prior verdicts, or prior attributions.
18. Cross-module reads use `shared/contracts` only.
19. Cross-module writes use outbox events only.
20. Duplicate diagnostic completion handling still returns the existing verdict and creates no duplicate attribution set.
21. Claims workflow, loss impact, report/PDF generation, Traccar, real-time IoT, route optimization, predictive analytics, and advanced dashboards remain unimplemented.
