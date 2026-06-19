# ADR-0008: Network Hub Tenancy

**Status:** Approved

**Context:**
Unlike a simple SaaS where each tenant only sees their own data, this platform is a network where organizations interact (Retailers, Suppliers, Carriers). They need to share data selectively.

**Decision:**
The platform models a network of participants.

**Participants:**
- Retailers
- Suppliers
- Carriers
- Warehouses

Visibility is relationship-based.

**Consequences:**
- Standard tenant-isolation RLS is not enough. The visibility model requires traversing `participant_relationships` to determine if Tenant A can see Tenant B's data on a specific shipment.

**Risks:**
- Complex query joins for visibility checks could impact performance.
- Security breaches if relationships are evaluated incorrectly.

**Enforcement Rules:**
- Visibility filters must be applied universally at the data access layer, driven by explicit relationship grants.
- Tenant access alone is insufficient for data visibility.
- Visibility must also pass participant relationship checks.
- Data access policies must evaluate both tenant_id and participant visibility.