# ADR-0010: Authorization and Visibility Separation

**Status:** Approved

**Context:**
Mixing what a user is allowed to do (RBAC) with what data a user is allowed to see (Visibility) creates tangled, hard-to-maintain security logic.

**Decision:**
**Authorization:**
User → Membership → Role → Permission

**Visibility:**
User → Participant → Relationships → Data

These concerns must remain separate.

**Consequences:**
- The API layer will need distinct mechanisms to evaluate authorization (e.g., endpoint guards checking `permissions`) and visibility (e.g., data access layers injecting `participant_id` filters).

**Risks:**
- Developers might accidentally use roles to filter data (e.g., "if Admin, show all") bypassing the participant relationship model.

**Enforcement Rules:**
- RBAC permissions dictate API access. Participant relationships dictate Row-Level Security (RLS) and query filters. Do not cross these streams.