# ADR-0003: Shipment as Central Aggregate

**Status:** Approved

**Context:**
The system models the supply chain and cold chain tracking. We need a primary focal point around which other domains pivot to ensure clear relationships and tracing.

**Decision:**
Shipment is the primary business aggregate around which custody, observations, diagnosis, claims, and evidence are organized.

**Consequences:**
- `shipment_id` becomes the central correlation piece across multiple modules.
- The Shipment & Custody context acts as the core upstream publisher for many processes.

**Risks:**
- The Shipment aggregate could become a "god object" if we are not careful to separate concerns into other aggregates (like Claims or Diagnosis).

**Enforcement Rules:**
- Do not bloat the Shipment aggregate with diagnosis rules or claim statuses. Keep those in their respective bounded contexts and reference the `shipment_id`.