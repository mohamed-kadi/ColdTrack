# ADR-0013: Observation Immutability

**Status:** Approved

**Context:**
Observations (e.g., IoT temperature readings) are facts about the physical world. Modifying them destroys the system's credibility and auditability.

**Decision:**
Observations are append-only.

Corrections create new observations.
Existing observations are never modified.

**Consequences:**
- Storage systems for observations must be optimized for high-volume writes and reads, with no update overhead.
- If a sensor sends a correction, it is logged as a new observation (potentially with a superseding flag), but the original remains.

**Risks:**
- Querying for the "true" state of observations requires logic to resolve corrections on the fly.

**Enforcement Rules:**
- Database permissions for the `observations` table must explicitly deny `UPDATE` and `DELETE` operations.