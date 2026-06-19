# ADR-0005: AI Cannot Assign Fault

**Status:** Approved

**Context:**
Artificial Intelligence can assist in making sense of complex data, but it lacks the determinism and legal accountability required to assign fault in commercial supply chain disputes.

**Decision:**
AI may summarize, explain, and recommend.

**AI may not:**
- determine responsibility
- assign blame
- generate verdicts

Only deterministic diagnosis can do that.

**Consequences:**
- The core diagnostic engine must be built using deterministic rules (e.g., threshold checks against contracts).
- AI features are limited to the presentation and assistance layers (e.g., explaining a generated verdict to a user).

**Risks:**
- Users may misinterpret AI summaries as official verdicts if the UI does not clearly separate the two.

**Enforcement Rules:**
- No AI/LLM calls in the core path of `DiagnosticRun` execution or `Verdict` generation.
- AI output must be labeled as explanatory, not authoritative.
- Official Evidence Packages must clearly distinguish deterministic verdicts from AI-generated summaries.
- No AI-generated text may modify Verdict, ResponsibilityAttribution, DecisionTrace, or EvidenceManifest.