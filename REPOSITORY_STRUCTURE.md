# Repository and Module Structure Design

This document defines the repository layout, architectural boundaries, and dependency rules for the ColdTrack application. The design strictly enforces the Modular Monolith architecture, Domain-Driven Design (DDD), Clean Architecture principles, and the approved Architecture Decision Records (ADRs), particularly **ADR-0001: No Cross-Module Database Access**.

Canonical lifecycle and event terminology is defined in [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md). Sprint 1 provisional runtime names are compatibility terms only.

## 1. Full Repository Tree

```text
ColdTrack/
├── .github/
│   └── workflows/              # CI checks to enforce boundaries (ArchUnit) and tests
├── docs/                       # Architecture, ADRs, Domain, Events
├── frontend/                   # Frontend SPA (React/Angular) - MVP scope
│   ├── public/
│   └── src/
│       ├── core/               # Shared frontend components, API clients
│       └── features/           # Feature-sliced frontend modules
├── backend/                    # Modular Monolith (Java 17 / Spring Boot 3)
│   ├── src/main/java/com/coldtrack/
│   │   ├── ColdTrackApplication.java # Spring Boot Application entry point
│   │   ├── shared/             # Shared Kernel (Domain events, common value objects, contracts)
│   │   ├── platform/           # Platform Infrastructure (DB configuration, Event Bus, Outbox Relay)
│   │   └── modules/            # Bounded Contexts (Strict boundaries)
│   │       ├── identityaccess/
│   │       ├── networktrust/
│   │       ├── masterdata/
│   │       ├── shipmentcustody/
│   │       ├── contractscompliance/
│   │       ├── observationsinspections/
│   │       ├── dataqualitytrust/
│   │       ├── diagnosis/
│   │       ├── lossimpact/
│   │       ├── claimsworkflow/
│   │       └── evidence/
│   ├── src/main/resources/
│   │   ├── application.yml     # Configuration properties
│   │   └── db/migration/       # Flyway database migrations organized by module
│   ├── src/test/java/com/coldtrack/ # Unit, Integration (Testcontainers), Architecture (ArchUnit) tests
│   ├── docker-compose.yml      # Local development (PostgreSQL, Message Broker)
│   └── pom.xml / build.gradle  # Build configuration
└── README.md
```

## 2. Backend Module Structure

Each module inside `backend/src/main/java/com/coldtrack/modules/` strictly follows Clean Architecture:

```text
module_name/
├── domain/                     # Pure Java. Zero framework dependencies (No Spring, JPA, Hibernate, Lombok, Jackson). Entities, Value Objects, Domain Events, Repository Interfaces.
├── application/                # Use cases, Command/Query handlers, Application interfaces. Depends on Domain.
├── infrastructure/             # DB Repositories (Spring Data JPA), external service adapters. Persistence models. Depends on Domain and Application.
│   └── persistence/            # SQL queries, Outbox pattern implementation for this module.
└── presentation/               # API Controllers (Spring MVC), HTTP/gRPC handlers, Event Listeners.
    ├── api/                    # REST endpoints.
    └── messaging/              # Consumers for domain events from other modules.
```

## 3. Frontend Structure (MVP)

The frontend is organized by feature, supporting only the defined MVP screens.

```text
frontend/src/
├── core/                       # Auth context, API client, Layout components
├── features/
│   ├── auth/                   # Login
│   ├── shipments/              # Shipment list, detail, creation
│   ├── custody/                # Custody timeline viewer
│   ├── observations/           # CSV observation import
│   ├── inspections/            # Inspection form
│   ├── diagnosis/              # Diagnosis result viewer
│   ├── loss_impact/            # Loss impact form
│   ├── claims/                 # Claim detail
│   └── evidence/               # Evidence package viewer
└── App.tsx                     # Routing and composition
```

## 4. Shared Kernel Structure

Located at `backend/src/main/java/com/coldtrack/shared/`. It must stay minimal to prevent tight coupling.

```text
shared/
├── events/                     # Standardized Domain Event interfaces/records (ADR-0011)
├── valueobjects/               # E.g., Money, Location, TenantID
├── errors/                     # Standardized error types (e.g., NotFound, Unauthorized)
└── contracts/                  # Published read contracts/interfaces for cross-module queries (e.g. ShipmentQueryContract)
```

## 5. Infrastructure Structure (Platform)

Located at `backend/src/main/java/com/coldtrack/platform/`.

```text
platform/
├── database/                   # Database connection pooling and global transaction management
├── eventbus/                   # In-memory event bus or message broker client config
├── outbox/                     # Transactional Outbox Relay daemon/scheduler
├── telemetry/                  # Logging, metrics, tracing configuration
└── auth/                       # JWT validation filters/interceptors
```

## 6. Testing Structure

- **Unit Tests:** JUnit 5. Co-located with the code in `src/test/java/com/coldtrack/...`.
- **Integration Tests:** Use Testcontainers for PostgreSQL to test database repositories (infrastructure layer) against a real database.
- **E2E / Cross-Module Tests:** Test API boundaries and event flows across the monolith.
- **Architecture Tests:** Use ArchUnit to actively enforce module boundaries, forbidden dependencies, and clean architecture layers (e.g., ensuring domain has no Spring/JPA dependencies).

## 7. Dependency Rules

1. **Domain Layer:** Pure Java. Zero framework or cross-module dependencies. Must not import Spring, JPA, Hibernate, Lombok, Jackson, or framework annotations. JPA entities must not be used as domain entities.
2. **Application Layer:** Depends only on its own Domain layer and Shared Kernel. Spring annotations are permitted. Repository interfaces may belong here or in domain.
3. **Infrastructure Layer:** Depends on Domain, Application, and Platform Infrastructure. Contains persistence models and repository implementations (Spring Data JPA / Hibernate allowed).
4. **Presentation Layer:** Depends on Application layer. Must not contain business logic.
5. **Cross-Module Boundaries:** Modules may only communicate via public read interfaces or asynchronous domain events.

## 8. Allowed Imports

- `domain/` -> `java.*`, `shared/`
- `application/` -> `domain/`, `shared/`, Spring Context (for DI/transactions)
- `infrastructure/` -> `domain/`, `application/`, `platform/`, Spring Data, Hibernate, external SDKs
- `presentation/` -> `application/`, `domain/`, `platform/`, Spring Web
- `module_a.application.*` -> `module_b.shared.contracts.*` (Only for synchronous Read queries using Shared Contracts)

## 9. Forbidden Imports

- No module may directly import another module’s `infrastructure/` layer.
- No module may directly access another module’s repositories or database connections.
- `domain/` cannot import `application/`, `infrastructure/`, `presentation/`, or any external framework/library (except standard Java).
- AI-related code (if added later) MUST NOT be reachable from the `diagnosis/` execution path.

## 10. Module Public Interfaces

Modules expose public interfaces exclusively for **queries** (Read Models). State changes (Writes) across modules MUST occur via Domain Events.

Example: `shipmentcustody` exposes a `ShipmentQueryContract` interface that `diagnosis` can call to read the custody timeline.

## 11. Domain Event Publishing Flow

1. **Domain Logic:** The Domain Entity generates a Domain Event.
2. **Application Use Case:** Saves the Entity state AND the Domain Event into the database within a **single local transaction** using Spring `@Transactional`.
3. **Infrastructure Repository:** Inserts the event into the module's localized `outbox_events` table.

## 12. Outbox Relay Location

Located in `backend/src/main/java/com/coldtrack/platform/outbox/`.
A scheduled Spring task continuously polls (or tails the WAL) the outbox tables of all modules, publishes the events to the Event Bus, and marks them as published.

## 13. Read Model Projection Location

Projections reside in the `application/` and `infrastructure/` layers of the **consuming** module.
Example: If `claimsworkflow` needs a list of shipments, it listens to `ShipmentCommissioned` events and updates its own read-only `claims_shipment_summary` table via its own repository.

## 14. Migration Organization

Located in `backend/src/main/resources/db/migration/`. Flyway owns all database migrations. Migrations are strictly separated by bounded context prefix to enforce ownership.
Example:
- `V1_1__shipmentcustody_create_shipments.sql`
- `V1_2__identityaccess_create_users.sql`

## 15. Configuration and Secrets Organization

Located in `backend/src/main/resources/`. Mapped via Spring configuration.
- `application.yml` (App structure and profiles)
- Environment variables inject secrets and DB URIs (e.g., via Docker Compose or K8s).

## 16. CI Checks to Enforce Boundaries

Implemented in `.github/workflows/`.
Uses **ArchUnit** tests to statically analyze imports during the build and fail if:
- Module A imports Module B's internal packages or infrastructure.
- Domain layer imports Infrastructure or Frameworks.

---

## Backend Bounded Contexts Detail

### 1. identityaccess
- **Responsibility:** Authentication, User management, Roles.
- **Domain:** User, Role, Permissions.
- **Application:** Login, Register, AssignRole.
- **Infrastructure:** JWT token generation, User Repository.
- **Public Interfaces:** UserInfoQuery.
- **Events Published:** `UserCreated`, `UserRoleUpdated`.
- **Events Consumed:** None.
- **Tables Owned:** `users`, `roles`, `user_roles`.
- **Forbidden:** Cannot access any domain tables.

### 2. networktrust
- **Responsibility:** Network hub tenancy, Partner onboarding.
- **Domain:** Hub, Participant, Relationship, Visibility.
- **Application:** RegisterParticipant, ManageRelationships.
- **Infrastructure:** Participant Repository.
- **Public Interfaces:** ParticipantQueryContract.
- **Events Published:** `ParticipantRegistered`, `VisibilityGranted`.
- **Events Consumed:** None.
- **Tables Owned:** `hubs`, `participants`, `relationships`, `visibilities`.
- **Forbidden:** Cannot access shipment or observation tables.

### 3. masterdata
- **Responsibility:** Static/reference data (Ports, Products, Thresholds).
- **Domain:** ProductRule, LocationData.
- **Application:** CRUD Master Data.
- **Infrastructure:** Master Data Repository.
- **Public Interfaces:** ProductRulesQuery, LocationQuery.
- **Events Published:** `ProductRuleUpdated`.
- **Events Consumed:** None.
- **Tables Owned:** `products`, `locations`, `rules`.
- **Forbidden:** Cannot access transactional tables.

### 4. shipmentcustody
- **Responsibility:** Core aggregate. Tracks shipment lifecycle and custody transfers.
- **Domain:** Shipment, CustodyTransfer, Leg.
- **Application:** CommissionShipment, InitiateCustodyTransfer, CompleteCustodyTransfer, DeliverShipment, AcceptShipment, RejectShipment.
- **Infrastructure:** Shipment Repository.
- **Public Interfaces:** ShipmentQueryContract, CustodyTimelineQuery.
- **Events Published:** `ShipmentCommissioned`, `CustodyTransferInitiated`, `CustodyTransferred`, `ShipmentDelivered`, `ShipmentAccepted`, `ShipmentRejected`.
- **Events Consumed:** `ParticipantRegistered`.
- **Tables Owned:** `shipments`, `shipment_items`, `custody_transfers`, `shipment_legs`.
- **Forbidden:** Cannot access observations or diagnosis directly.

### 5. contractscompliance
- **Responsibility:** SLA and contract definitions between hubs and partners.
- **Domain:** Contract, SLA.
- **Application:** DefineContract, SnapshotContractForShipment.
- **Infrastructure:** Contract Repository.
- **Public Interfaces:** ContractSnapshotQueryContract.
- **Events Published:** `ContractSnapshotted`.
- **Events Consumed:** `ShipmentCommissioned`.
- **Tables Owned:** `contracts`, `slas`.
- **Forbidden:** Cannot access raw observations.

### 6. observationsinspections
- **Responsibility:** Immutable recording of environmental data and physical inspections.
- **Domain:** Observation, InspectionReport.
- **Application:** ImportObservations (CSV), SubmitInspection.
- **Infrastructure:** Time-series DB/table repository, Blob storage for CSV.
- **Public Interfaces:** ObservationQueryService.
- **Events Published:** `ObservationRecorded`, `ObservationBatchImported`, `InspectionCompleted`, `InspectionFailed`.
- **Events Consumed:** None in Sprint 2. Uploads validate shipment existence through `ShipmentQueryContract`; a `ShipmentCommissioned` projection may be added with lifecycle modernization.
- **Tables Owned:** `observation_import_batches`, `observation_import_rows`, `observations`, `inspections`.
- **Forbidden:** Cannot access shipment custody rules directly.

### 7. dataqualitytrust
- **Responsibility:** Validating and scoring incoming observation data.
- **Domain:** QualityAssessment, DataQualityAnomaly, ValidationRule.
- **Application:** EvaluateObservationStream.
- **Infrastructure:** Quality Repository.
- **Public Interfaces:** QualityScoreQuery.
- **Events Published:** `DataQualityAnomalyDetected`, `QualityAssessmentCompleted`.
- **Events Consumed:** `ObservationBatchImported`.
- **Tables Owned:** `quality_assessments`, `quality_anomalies`, `processed_events`.
- **Forbidden:** Cannot access diagnosis logic.

### 8. diagnosis
- **Responsibility:** Deterministic evaluation of rules against observations to detect anomalies. Responsibility Attribution and Verdict lifecycle ownership.
- **Domain:** DiagnosisResult, RuleEvaluation, Verdict.
- **Application:** ExecuteDiagnosticRun, IssueVerdict.
- **Infrastructure:** Diagnosis Repository.
- **Public Interfaces:** DiagnosisResultQuery.
- **Events Published:** `DiagnosticRunCompleted`, `VerdictIssued`.
- **Events Consumed:** `QualityAssessmentCompleted`, `ShipmentRejected`.
- **Tables Owned:** `diagnoses`, `anomalies`, `verdicts`.
- **Rules:** Diagnosis owns Verdict lifecycle and Responsibility Attribution.
- **Forbidden:** MUST NOT contain AI code. Cannot directly query raw observation tables outside of approved read models.

### 9. lossimpact
- **Responsibility:** Quantifying the physical or financial loss of a verdict.
- **Domain:** LossEstimate.
- **Application:** CalculateLossImpact.
- **Infrastructure:** Loss Repository.
- **Public Interfaces:** LossImpactQuery.
- **Events Published:** `LossImpactCalculated`.
- **Events Consumed:** `VerdictIssued`.
- **Tables Owned:** `loss_impacts`.
- **Forbidden:** Cannot access core shipment state.

### 10. claimsworkflow
- **Responsibility:** Managing the workflow of financial claims based on losses and contracts.
- **Domain:** Claim, ClaimStatus.
- **Application:** OpenClaim, UpdateClaimStatus.
- **Infrastructure:** Claim Repository.
- **Public Interfaces:** ClaimQuery.
- **Events Published:** `ClaimOpened`, `ClaimStatusChanged`, `ClaimResponseSubmitted`, `ClaimResolved`.
- **Events Consumed:** `VerdictIssued`, `LossImpactCalculated`.
- **Tables Owned:** `claims`, `claim_history`.
- **Rules:** Claims consume Verdicts but never create or modify them.
- **Forbidden:** Cannot access observations or data quality directly.

### 11. evidence
- **Responsibility:** Generating immutable evidence packages for dispute resolution.
- **Domain:** EvidencePackage.
- **Application:** GenerateEvidencePackage.
- **Infrastructure:** Package Repository, Blob Storage integration.
- **Public Interfaces:** EvidencePackageQuery.
- **Events Published:** `EvidencePackageGenerated`.
- **Events Consumed:** `ClaimOpened`, `VerdictIssued` (from Diagnosis), `LossImpactCalculated`.
- **Tables Owned:** `evidence_packages`.
- **Forbidden:** Evidence builds and owns its own evidence projections. Evidence may not directly query transactional tables owned by other modules.

### 12. platforminfrastructure
- **Responsibility:** Technical foundation (Outbox relay, Event bus, Database pooling).
- **Domain:** N/A (Technical layer).
- **Application:** N/A.
- **Infrastructure:** DB Driver, Kafka/RabbitMQ client.
- **Public Interfaces:** N/A.
- **Events Published:** System-level events (e.g., `WorkerFailed`).
- **Events Consumed:** N/A.
- **Tables Owned:** `outbox_events` (shared schema), `schema_migrations` (Flyway history).
- **Forbidden:** Cannot contain any business logic.
