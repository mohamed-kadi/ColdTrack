# ADR-0002: Modular Monolith First

**Status:** Approved

**Context:**
The platform needs to be delivered iteratively while maintaining a robust architecture. Jumping straight into microservices introduces significant operational overhead and distributed systems complexity too early in the lifecycle.

**Decision:**
The MVP will be implemented as a modular monolith.

**Reasons:**
- Lower complexity
- Faster iteration
- Easier deployment
- Preserves future extraction path

**Consequences:**
- Code will reside in a single repository and deploy as a single unit initially.
- Requires strict discipline to maintain logical boundaries within the monolith.

**Risks:**
- Modules may become tightly coupled if boundaries are not enforced (see ADR-0001).

**Enforcement Rules:**
- The repository structure must explicitly reflect the bounded contexts as top-level directories/modules.
- No shared "global" domains or utilities that violate context boundaries, except strictly defined shared kernels.