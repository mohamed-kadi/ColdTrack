# ADR-0001: No Cross-Module Database Access

**Status:** Approved

**Context:**
To maintain modularity and allow future extraction of microservices, data ownership must be strictly enforced. Sharing database tables across bounded contexts leads to tight coupling and undermines the modular architecture.

**Decision:**
Each bounded context owns its transactional tables. Other contexts may not directly access those tables.

**Allowed:**
- Published Interfaces (APIs/Facades)
- Domain Events (via Outbox/Event Bus)
- Read Models (Projections)

**Forbidden:**
- Cross-module SQL joins
- Direct repository access across contexts

**Consequences:**
- Requires careful design of APIs and Events for cross-context communication.
- May lead to some data duplication in Read Models.
- Ensures high cohesion and low coupling between modules.

**Risks:**
- Developers might bypass boundaries for performance or convenience if not strictly enforced.

**Enforcement Rules:**
- Repositories must be encapsulated within their respective modules (e.g., using package-private or internal visibility).
- Static analysis tools (e.g., ArchUnit, eslint-plugin-boundaries) must enforce module boundaries.
- Repository imports across bounded contexts are forbidden.
- Infrastructure classes from one module may not be imported by another module.
- Only application-level published interfaces may be imported.