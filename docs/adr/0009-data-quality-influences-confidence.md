# ADR-0009: Data Quality Influences Confidence

**Status:** Approved

**Context:**
IoT sensors can fail, send duplicate data, or drift. If the raw data is flawed, the diagnosis will be flawed.

**Decision:**
Poor evidence quality reduces confidence.

Data quality never modifies raw evidence.

**Consequences:**
- The system must calculate and store a `confidence_score` (e.g., via `quality_assessments`).
- Diagnoses and claims workflows will use this score to determine if a verdict requires manual review due to low confidence.
- Raw observation data is strictly preserved exactly as received.

**Risks:**
- Determining the formula for confidence scoring can be complex and domain-specific.

**Enforcement Rules:**
- The Data Quality context evaluates observations but outputs assessments; it does not issue UPDATE statements against the `observations` table.