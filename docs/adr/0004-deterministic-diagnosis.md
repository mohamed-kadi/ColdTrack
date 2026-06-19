# ADR-0004: Deterministic Diagnosis

**Status:** Approved

**Context:**
When disputes arise over cold chain breaches, the system must assign responsibility. To be trusted by all participants, this process cannot be subjective or random.

**Decision:**
Diagnosis must be reproducible.

**Rules:**
- Same inputs produce same outputs
- Diagnosis is evidence-based
- Diagnosis is auditable

**Consequences:**
- Diagnostic logic must be pure functions isolated from external state or time.
- All inputs (contracts, observations, custody) must be frozen or perfectly versioned at the time of diagnosis.

**Risks:**
- Late-arriving observations or data corrections could invalidate past diagnoses unless carefully managed via versioning.

**Enforcement Rules:**
- Diagnosis functions must not perform side-effecting database reads directly; inputs must be gathered and passed into the diagnostic engine.
- Diagnostic engine must receive an immutable DiagnosticInput object.
- The engine may not query repositories during evaluation.
- The engine may not call external services during evaluation.
- The engine may not access current time during evaluation.
- The engine may not generate random values during evaluation.