# ColdTrack

ColdTrack Sprint 1 provides JWT login, network participant onboarding, shipment creation,
custody handoffs, completion, and a chronological custody timeline.

Sprint 1 was accepted on 2026-05-31. See [`TECHNICAL_DEBT_REGISTER.md`](TECHNICAL_DEBT_REGISTER.md), [`LIFECYCLE_NAMING_STANDARD.md`](LIFECYCLE_NAMING_STANDARD.md), and [`SPRINT_2_PLAN.md`](SPRINT_2_PLAN.md) for the accepted deferrals, canonical terminology, and Sprint 2 plan.

## Run locally

Requirements: Java 17, Maven, and Docker.

```bash
cd backend
docker compose up -d
mvn spring-boot:run
```

Open `http://localhost:8080`.

Local demo credentials:

```text
admin@coldtrack.local
coldtrack-demo
```

## Verify

```bash
cd backend
mvn test
```
