# ADR-0007: Immutable Evidence Packages

**Status:** Approved

**Context:**
For a claim or dispute to be legally and commercially defensible, the evidence proving a breach must be tamper-proof and verifiable by third parties.

**Decision:**
Evidence packages are append-only.

**Rules:**
- Never modify
- Create new versions
- Maintain hashes

**Consequences:**
- Any change in the underlying diagnosis or observation data requires generating a new `EvidencePackageVersion`.
- Requires robust blob storage and hashing mechanisms.

**Risks:**
- Storage costs could grow if large evidence packages are generated frequently and redundantly.

**Enforcement Rules:**
- The `evidence_manifests` table must not allow updates.
- Storage URLs must point to immutable blobs (e.g., S3 with object lock or write-once policies).