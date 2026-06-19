# Repository & Database Rules

This document defines how database access, persistence, and inter-module data sharing must be implemented, strictly enforcing ADR-0001 (No Cross-Module Database Access).

## 1. Database Segregation (ADR-0001)
- **No Shared Tables:** A module must never perform a SQL `JOIN` against a table owned by another module.
- **Logical Schemas/Prefixes:** Tables must be prefix-namespaced or placed in distinct logical schemas to clearly denote ownership (e.g., `identityaccess_users`, `shipmentcustody_shipments`).
- **Cross-Module Reads:** If Module A needs data from Module B, it must:
  1. Rely on an asynchronous Domain Event published by Module B to build its own localized Read Model.
  2. Perform a synchronous query using an explicitly published Java interface in the `shared/contracts` package.
- **Module Isolation Rules:**
  - No module may import another module’s JPA entities.
  - No module may import another module’s Spring Data repositories.
  - Cross-module synchronous reads must use shared/contracts interfaces only.
  - Cross-module writes must use events only.

## 2. Infrastructure vs. Domain
- **Repository Interfaces:** Defined in the Domain (or Application) layer. They must use pure Domain Entities as arguments and return types.
- **Repository Implementations:** Reside in the Infrastructure layer.
- **JPA Entities:** Spring Data `@Entity` classes must live in the Infrastructure layer. The Repository implementation is responsible for mapping between pure Domain Entities and Infrastructure JPA Entities during `save()` and `findById()` operations.

## 3. Database Migrations (Flyway)
- **Tool:** Flyway is the exclusive mechanism for database schema changes.
- **Organization:** Migration scripts must be organized by bounded context and stored in `src/main/resources/db/migration/`.
- **Naming:** Follow strict naming conventions (e.g., `V1_0__shipmentcustody_init.sql`).
- **Ownership:** A migration script must only modify tables owned by its respective module.

## 4. The Outbox Table
- Every module that publishes events must have its own outbox table (e.g., `shipmentcustody_outbox`).
- The schema for outbox tables must be standardized across the application to allow the Platform outbox relay to process them uniformly.
