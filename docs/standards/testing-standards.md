# Testing Standards

This document defines the testing strategy for the ColdTrack project to ensure high confidence and structural integrity.

## 1. Unit Testing (Domain & Application)
- **Framework:** JUnit 5.
- **Domain Tests:** Must execute with 0% Spring Context. Domain logic should be tested using pure Java instantiation. These tests must be fast and exhaustive.
- **Mocking:** Do not mock Domain Entities or Value Objects; use real instances. Mock Infrastructure components (like Repositories) when testing Application layer Use Cases using Mockito.

## 2. Integration Testing (Infrastructure)
- **Framework:** Testcontainers.
- **Database:** All repository implementations (Spring Data JPA) must be tested against a real PostgreSQL database spun up via Testcontainers. In-memory databases like H2 are forbidden for integration tests to prevent dialect-specific false positives.
- **Migrations:** Tests must ensure Flyway migrations run cleanly against the test container before executing repository tests.

## 3. Architecture Testing (ArchUnit)
- **Tool:** ArchUnit.
- **Enforcement:** Every module must have an ArchUnit test suite that runs during the standard build.
- **Rules Verified:**
  - `domain` packages do not import `org.springframework.*`, `jakarta.persistence.*`, `org.hibernate.*`, `lombok.*`, or `com.fasterxml.jackson.*`.
  - Layer dependencies point strictly inward (Clean Architecture).
  - Module A does not directly access Module B's `infrastructure` or `presentation` packages.
  - No cross-module infrastructure imports.
  - Cross-module queries are strictly limited to the `shared/contracts` package.

## 4. End-to-End (E2E) Testing
- **Scope:** Tests that cross module boundaries to verify the end-to-end system flow.
- **Trigger:** Tests should invoke REST endpoints, verify synchronous responses, and wait for asynchronous Domain Events to propagate via the Outbox to downstream modules.

## 5. Required Specific Tests
The following tests are mandatory to verify core system behaviors:
- **Outbox Persistence:** Verify outbox event persistence occurs in the same transaction as the aggregate update.
- **Consumer Idempotency:** Verify duplicate event delivery idempotency for event consumers.
- **Event Metadata:** Verify event metadata completeness.
- **Deterministic Diagnosis:** Verify deterministic diagnosis where the same input produces the same output.
