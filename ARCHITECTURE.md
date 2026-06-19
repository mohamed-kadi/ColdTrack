# Supply Chain Diagnosis & Intelligence Platform
## Architecture Document (Revised)

### 1. Product Vision & Positioning
**Positioning:** Supply Chain Claims Intelligence (not fleet tracking, GPS tracking, or generic supply chain visibility).
**Value Proposition:** Help retailers, suppliers, and carriers understand why shipments were rejected, who is responsible, what evidence proves it, how much the rejection cost, and what action should happen next.
**Vision:** The platform is the ultimate source of truth for multi-party supply chain operations. It transforms raw logistics events and observations (human and machine) into actionable intelligence. By centering on the shipment lifecycle, immutable evidence, and strict chain of custody, it acts as a neutral arbiter.

### 2. Core User Personas
- **Anchor Tenant (Retailer/Receiver):** Drives platform adoption. Needs to record receipts, automate rejections, and generate defensible evidence packages to avoid paying for spoiled goods.
- **Supplier / Carrier (Network Participants):** Initially receive read-only evidence packages. Eventually interact via the platform to respond to claims.

### 3. Main Business Workflows
- **Contract & SLA Snapshotting:** When a shipment is commissioned, the relevant SLAs (temperature, time, quality) are frozen and attached to the shipment.
- **Chain of Custody Tracking:** Precise, cryptographically auditable tracking of who legally possesses the goods at any given moment.
- **Observation Ingestion:** Asynchronous collection of normalized facts (human inspections, API imports, IoT telemetry).
- **Diagnostic Evaluation (State-Triggered):** Upon key state changes (Handoff, Rejection, Delivery), the engine evaluates accumulated observations against the snapshotted contract.
- **Evidence & Claim Generation:** Producing an immutable, explainable report of a failure to be shared with partners.

### 4. Bounded Contexts
1. **Shipment & Custody Context:** Manages the lifecycle, routing, and legal chain of custody (who has the goods).
2. **Network & Trust Context:** Manages multi-party relationships, visibility rules, and cross-company identities (replaces standard IAM for domain concepts).
3. **Observations Context:** A unified context for all incoming facts—whether from a QA inspector's iPad, a CSV import, or a Traccar IoT gateway.
4. **Contracts & Compliance Context:** Manages the SLA templates, product constraints, and snapshots them into immutable "Shipment Contracts".
5. **Data Quality & Trust Context:** Evaluates the reliability of evidence (detects missing observations, clock drift, gaps) and produces confidence modifiers.
6. **Diagnosis & Claims Context:** The central intelligence engine. Evaluates Observations against Shipment Contracts based on Custody windows to produce explainable Verdicts. *(Note: "Claims" has been split into a dedicated Workflow context).*
7. **Loss Impact Context:** Estimates the financial and operational business impact of a rejection, consuming inputs from Diagnosis, Shipment, and Inventory.
8. **Claims Workflow Context:** Manages the human/legal/business resolution process after a diagnostic verdict is rendered (assigning claims, tracking status, capturing responses).
9. **Master Data Context:** Versioned reference data (Locations, Products).
10. **[Future] Availability & Inventory Impact Context:** Connects rejected shipments to store availability, estimating stockout risks and replacement urgency (Not in MVP).
11. **[Future] Recommendations & Continuous Improvement Context:** Generates and tracks corrective actions based on historical incidents to support continuous operational improvement (Not in MVP).

### 5. Responsibility of Each Bounded Context
- **Shipment & Custody:** The state machine of movement and possession.
- **Network & Trust:** Answers "Is Supplier A allowed to see Carrier B's observations on this shipment?"
- **Observations:** Pure fact storage. Translates physical/external reality into normalized platform data.
- **Contracts & Compliance:** Defines the bounds of acceptable reality.
- **Data Quality & Trust:** Validates timestamp alignment, detects suspicious gaps, and scores evidence completeness to qualify Diagnosis confidence.
- **Diagnosis:** The deterministic execution engine. Attributes likely responsibility based on facts. Never makes assumptions.
- **Loss Impact:** Calculates the cost. Produces financial/operational estimates (Direct Value, Lost Sales, Emergency Replenishment Cost) without deciding fault.
- **Claims Workflow:** Manages the real-world dispute. Tracks status (Open, Disputed, Resolved) and captures human responses and corrective actions.
- **[Future] Availability & Inventory Impact:** Connects supply chain failures to customer-facing availability on store shelves.
- **[Future] Recommendations & Continuous Improvement:** Consumes diagnoses, loss impacts, and historical data to generate actionable recommendations (e.g., "Require refrigeration pre-check"). Tracks implementation and measures effectiveness without mutating historical evidence.

### 6. Entities Inside Each Context
- **Shipment & Custody:** Shipment, CustodyTransfer, Leg.
- **Network & Trust:** NetworkParticipant, VisibilityPolicy.
- **Observations:** Observation (e.g., TemperatureReading, Photo, Signature, DefectLog).
- **Contracts:** ContractTemplate, ShipmentContract, Rule.
- **Data Quality:** QualityScore, GapEvent, Anomaly.
- **Diagnosis:** DiagnosticRun, Verdict, ResponsibilityAttribution, EvidencePackage, DecisionTrace.
- **Loss Impact:** LossEstimate, CostComponent (e.g., Direct Value, Replenishment).
- **Claims Workflow:** Claim, ClaimResponse, CorrectiveAction.
- **Master Data:** Product, Location.

### 7. Aggregates and Aggregate Roots
- **Shipment (Root):** Leg, CustodyTransfer.
- **ObservationStream (Root):** Observation.
- **ShipmentContract (Root):** Rule, Threshold.
- **Diagnosis (Root):** Verdict, DecisionTrace, EvidenceSnapshot.
- **LossEstimate (Root):** CostComponent.
- **Claim (Root):** ClaimResponse, CorrectiveAction.

### 8. Commands
- `CommissionShipment`, `InitiateCustodyTransfer`, `CompleteCustodyTransfer`, `DeliverShipment`, `AcceptShipment`, `RejectShipment`, `AppendObservation`, `ImportCsvObservations`, `SnapshotContractForShipment`, `ExecuteDiagnosticRun`, `EvaluateObservationStream`, `CalculateLossImpact`, `OpenClaim`, `SubmitClaimResponse`, `ResolveClaim`.

### 9. Queries
- `GetCustodyChain`, `GetShipmentObservations`, `GetExplainableDiagnosis`, `GenerateEvidenceReport`, `GetLossImpactSummary`, `GetClaimStatus`.

### 10. Domain Events
- `ShipmentCommissioned`, `CustodyTransferInitiated`, `CustodyTransferred`, `ShipmentDelivered`, `ShipmentAccepted`, `ShipmentRejected`.
- `ObservationRecorded`, `ObservationBatchImported`, `DataQualityAnomalyDetected`, `QualityAssessmentCompleted`.
- `DiagnosticRunCompleted`, `VerdictIssued`.
- `LossImpactCalculated`.
- `ClaimOpened`, `ClaimResponseSubmitted`, `ClaimResolved`, `CorrectiveActionCreated`.
- `[Future] StockoutRiskEstimated`.

### 11. Context Map
- **Master Data** is Upstream to Contracts, Shipment, and Loss Impact.
- **Observations** and **Data Quality** are Upstream fact-providers to Diagnosis.
- **Shipment & Custody** emits events consumed by Diagnosis and Loss Impact.
- **Contracts** provides the frozen rule-set to Diagnosis.
- **Diagnosis** is Downstream of Observations, Custody, Contracts, and Data Quality. It synthesizes facts to produce Verdicts.
- **Loss Impact** is Downstream of Diagnosis, Shipment, Product (Master Data), and optional Inventory inputs.
- **Claims Workflow** is Downstream of Diagnosis and Loss Impact, managing the human resolution process after verdicts are rendered.
- **[Future] Recommendations & Continuous Improvement** is Downstream of Diagnosis, Loss Impact, Claims Workflow, and Master Data.

### 12. Multi-Party / Network Tenancy Strategy
- **Flaw Addressed:** Standard `TenantId` siloing fails in B2B supply chains.
- **Solution:** "Network Hub" model. Entities belong to the Network, with `ParticipantIds`. Access is granted via explicit `VisibilityPolicy` in the Network Context. A shipment has an `OwnerId` (Retailer) but linked `ParticipantIds` (Supplier, Carrier). Database views or RLS use these participation links rather than a flat `TenantId`.

### 13. Telemetry Isolation & Anti-Corruption
- **Flaw Addressed:** Telemetry should never dictate business state or emit domain errors.
- **Solution:** Hardware gateways (Traccar, APIs) act purely as ACLs. They emit raw signals into the **Observations Context**. The Observations context normalizes this into an `ObservationRecorded` event (e.g., `Sensor ID 123 recorded 4°C at Lat/Lon`). The telemetry layer knows nothing about shipments, thresholds, or alerts.

### 14. Explainable Diagnosis Engine, Responsibility & AI Role
- **Flaw Addressed:** Simple IF/THEN rules do not hold up in B2B disputes. Black-box AI causes trust issues.
- **Solution:** The Diagnosis engine is strictly deterministic and produces a **DecisionTrace**. When a Verdict is issued, the engine persists the exact AST (Abstract Syntax Tree) path traversed, specific `Observation` IDs used, the exact `Custody` window applied, and the `ShipmentContract` version.
- **Explicit Responsibility Attribution:** Responsibility is not hidden inside a generic Verdict. A Verdict contains one or many `ResponsibilityAttributions` to handle shared fault (e.g., Carrier 70%, Warehouse 20%, Supplier 10%). Each `ResponsibilityAttribution` contains: `partyId`, `partyType` (Supplier | Carrier | Warehouse | RetailerInternal | Equipment | Unknown), `responsibilityPercentage`, `confidenceScore`, `evidenceRefs`, `custodyRefs`, `contractRuleRefs`, `explanation`, and `dataQualityModifiers`.
- **AI Role:** AI must NEVER be the sole source of fault attribution. AI is restricted to summarizing, translating, or suggesting corrective actions based *strictly* on the deterministic evidence. Every AI-generated statement in official reports must explicitly reference the structured evidence that supports it.

### 15. Scalability Model (Decoupled Evaluation)
- **Flaw Addressed:** Reacting to every IoT ping can DDOS the rule engine.
- **Solution:** `ObservationRecorded` events are stored synchronously but do NOT trigger diagnostics. The `ExecuteDiagnosticRun` command is asynchronous and state-driven (e.g., triggered only at Custody Transfer, at Final Delivery, or manually by a QA inspector).

### 16. Audit, Chain of Custody & Evidence Model
- Every `CustodyTransfer` requires dual-consent or deterministic physical evidence (e.g., a Geofence entry + matched Carrier ID).
- **EvidencePackage Contents:** To guarantee trust and defensibility, every generated EvidencePackage MUST include:
  1. **Shipment Summary** (IDs, key metadata).
  2. **Product/Batch Summary** (Items, lots, quantities).
  3. **Participant Summary** (Supplier, carrier, retailer details).
  4. **Custody Timeline** (exact windows of possession).
  5. **Observations Used** (the specific telemetry/QA facts evaluated).
  6. **Rules Evaluated** (the snapshotted contract thresholds).
  7. **Data Quality Warnings** (gaps, clock drifts, anomalies).
  8. **Diagnosis Verdict** (the overall outcome).
  9. **Responsibility Attributions** (detailed fault breakdown and percentages).
  10. **Confidence Score** (based on data quality).
  11. **Loss Impact Estimate** (financial/operational calculation).
  12. **Claim Status** (current state of the dispute).
  13. **Recommended Corrective Actions** (if available).
  14. **Cryptographic Hash** (proving non-tampering of the package).

### 17. Security Model
- API Gateway with JWT validation.
- Row-Level Security (RLS) driven by the `Network & Trust` participant mappings, not a static tenant ID.
- Immutable event store for Observations and Custody changes.

### 18. Observability Strategy
- OpenTelemetry tracing.
- Strict separation of Application Logs (infrastructure health) from Audit Logs (business domain events).

### 19. Event Catalog (Revised)
*(See Section 10 for domain event list)*

### 20. API Contract Proposal
- **RESTful APIs** for core commands and external Webhooks.
- **GraphQL** for dynamic frontend dashboards (timeline generation).

### 21. Database Design Proposal
- **PostgreSQL:** Core transactional data, Custody State, Contracts, Network relationships, and JSONB for the AST DecisionTrace.
- **TimescaleDB / ClickHouse:** For massive scale `Observations` appending.
- **Blob Storage:** Physical evidence (PDFs, Images).

### 22. Deployment Architecture
- Modular Monolith on Managed Containers (ECS / k8s).
- Distinct bounded contexts organized in distinct codebase modules, communicating via in-memory event bus (MVP) and Kafka/EventBridge (Scale).

### 23. Testing Strategy
- **Deterministic Diagnostic Tests:** Provide mock Observation arrays, Custody windows, and Contract snapshots -> Assert exact Verdict and DecisionTrace. (This is the most critical test suite).
- **Data Quality Tests:** Ensure confidence decreases when evidence has gaps (e.g., a 45-minute missing gap during transit).
- **Loss Impact Tests:** Ensure financial calculation is deterministic based on provided product value/quantities.
- **Claims Workflow Tests:** Ensure state transitions (Open -> Disputed -> Resolved) are valid.
- **AI Constraints:** Ensure AI summaries fail or are blocked if they cannot cite evidence references.
- **Data Integrity Tests:** CSV imports must reject invalid timestamps. Multi-party visibility rules must prevent evidence leakage.

### 24. Pre-Implementation Architecture Decision Records (ADRs)
Before writing code, produce ADRs for:
- Why modular monolith first
- Why microservice-ready module boundaries
- Why Network Hub tenancy instead of simple tenantId isolation
- Why Shipment is the central aggregate
- Why telemetry is isolated from business logic
- Why diagnosis is deterministic
- Why AI cannot assign fault directly
- Why evidence packages are cryptographically hashed
- Why diagnosis runs are state-triggered, not triggered by every observation

### 25. Reduced MVP Scope & Implementation Guardrails
The MVP must remain focused on strictly proving value for the Anchor Tenant (Retailer) generating verifiable, evidence-backed rejections to network partners.

**Included in MVP:**
- Shipment
- Custody
- Network participants
- Contract snapshot
- CSV/manual observations
- Data quality checks
- Deterministic diagnosis
- Responsibility attribution
- Loss impact estimate
- Basic claim workflow
- Evidence PDF/report

**Excluded (NOT in MVP):**
- AI chatbot
- AI fault attribution
- Real-time IoT
- Traccar integration
- Predictive analytics
- Route optimization
- Advanced dashboards
- Supplier/carrier self-service portals
- Recommendation engine implementation

### 26. Architecture Principle Reminder
*"The product is not successful when it says: 'Shipment rejected because temperature was high.' The product is successful when it says: 'Shipment rejected because temperature exceeded contract limits during carrier custody, here is the evidence, here is the responsible party, here is the financial impact, here is the operational impact, and here are the recommended corrective actions.'"*
