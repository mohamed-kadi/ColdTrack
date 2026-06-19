# Coding Standards

This document defines the coding standards for the ColdTrack project, ensuring alignment with our Modular Monolith architecture, Clean Architecture, and Domain-Driven Design (DDD) principles.

## 1. Technology Stack
- **Language:** Java 17
- **Framework:** Spring Boot 3
- **Build Tool:** Maven/Gradle

## 2. Layer Rules (Clean Architecture)

### Domain Layer
- **Purity:** Must be pure Java. Absolutely no framework dependencies.
- **Forbidden:** No Spring (`@Service`, `@Component`, etc.), no JPA/Hibernate (`@Entity`, `@Table`), no Lombok, no Jackson.
- **Components:** Entities, Value Objects, Domain Events, Domain Exceptions, Repository Interfaces.
- **State and Behavior:** 
  - Domain methods should enforce invariants.
  - Domain entities must not expose setters that allow invalid state transitions.
  - State transitions must happen through named behavior methods, not arbitrary field mutation.
- **Java 17 Features:** Extensively use `record` for Value Objects and Domain Events to guarantee immutability. Use modern switch expressions.

### Application Layer
- **Responsibility:** Orchestrates use cases. Does not contain core business logic. Application services orchestrate use cases but do not contain business rules.
- **Transactions:** Transaction boundaries (`@Transactional`) belong here to commit aggregate state and outbox events atomically.
- **Allowed:** Spring context annotations are permitted here for Dependency Injection.

### Infrastructure Layer
- **Responsibility:** Adapters for databases, messaging, and external APIs.
- **Persistence:** Spring Data JPA and Hibernate annotations go here. Create specific "Persistence Entities" that map to pure Domain Entities.
- **Implementations:** Implements the Repository interfaces defined in the Domain/Application layers.

### Presentation Layer
- **Responsibility:** Inbound API boundaries (Spring MVC `@RestController`).
- **Data Transfer:** Must not leak Domain Entities to the outside world. Always map to/from Request/Response DTOs.
- **Logic:** Must contain zero business logic. Only delegates to the Application layer.

## 3. Naming Conventions
- **Domain Events:** Past tense, reflecting a business fact (e.g., `ShipmentDelivered`, `VerdictIssued`).
- **Use Cases/Commands:** Imperative verbs, expressing intent (e.g., `TransferCustodyCommand`, `InitiateClaimUseCase`).
- **Value Objects:** Noun phrases (e.g., `Temperature`, `TrackingId`).
