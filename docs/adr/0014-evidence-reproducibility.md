# ADR-0014: Evidence Reproducibility

**Status:** Approved

**Context:**
Legal and commercial disputes can occur months or years after a shipment is completed. The platform must be able to prove exactly how a verdict was reached using the data as it existed at the time.

**Decision:**
Every evidence package must be reproducible from:
- Evidence Manifest
- Contract Version
- Observation Set
- Inspection Set
- Diagnostic Run

Years later.

**Consequences:**
- Requires strict versioning of contracts, read models, and aggregate states.
- Data retention policies for observations and contracts must align with legal dispute windows.

**Risks:**
- If any referenced data (e.g., a contract rule) is hard-deleted or updated in place without versioning, reproducibility is lost.

**Enforcement Rules:**
- Soft deletes or strict versioning must be used for all entities referenced by a `diagnostic_run` or `evidence_manifest`.