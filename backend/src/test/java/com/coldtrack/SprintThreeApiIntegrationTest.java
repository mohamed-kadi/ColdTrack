package com.coldtrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.coldtrack.modules.diagnosis.application.IssueVerdictService;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputHash;
import com.coldtrack.modules.diagnosis.domain.DiagnosticOutcome;
import com.coldtrack.modules.identityaccess.domain.UserAccount;
import com.coldtrack.platform.auth.JwtService;
import com.coldtrack.platform.outbox.OutboxRelayScheduler;
import com.coldtrack.testsupport.PostgresIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

class SprintThreeApiIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_B_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxRelayScheduler outboxRelayScheduler;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private IssueVerdictService issueVerdictService;

    @Test
    void completesSprintThreeBackendFlowAndPreservesTenantIsolationAndIdempotentVerdictIssuance()
            throws Exception {
        String token = login();
        String tenantBToken = jwtService.issue(new UserAccount(
                UUID.randomUUID(),
                TENANT_B_ID,
                "tenant-b@coldtrack.local",
                "",
                true));

        String supplierId = onboard(token, "Sprint Three Supplier", "SUPPLIER");
        String shipmentId = createShipment(token, supplierId);
        String batchId = importObservations(token, shipmentId);

        outboxRelayScheduler.processOutboxEvents();

        mockMvc.perform(get("/api/shipments/{id}/data-quality", shipmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batchId))
                .andExpect(jsonPath("$.policyVersion").value("QUALITY_POLICY_V1"))
                .andExpect(jsonPath("$.confidenceScore", notNullValue()));

        JsonNode contractSnapshot = createContractSnapshot(token, shipmentId, supplierId);
        String contractSnapshotId = contractSnapshot.get("snapshotId").asText();
        mockMvc.perform(get(
                                "/api/shipments/{id}/contract-snapshots/{snapshotId}",
                                shipmentId,
                                contractSnapshotId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());

        JsonNode evidencePackage = createEvidencePackage(token, shipmentId, contractSnapshotId);
        String evidencePackageId = evidencePackage.get("packageId").asText();
        mockMvc.perform(get(
                                "/api/shipments/{id}/evidence-packages/{packageId}",
                                shipmentId,
                                evidencePackageId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());

        JsonNode firstRun = runDiagnosis(token, shipmentId, evidencePackageId);
        String runId = firstRun.get("runId").asText();
        String diagnosticInputHash = firstRun.get("diagnosticInputHash").asText();
        assertThat(diagnosticInputHash).matches("[0-9a-f]{64}");

        JsonNode secondRun = runDiagnosis(token, shipmentId, evidencePackageId);
        assertThat(secondRun.get("runId").asText()).isEqualTo(runId);
        assertThat(secondRun.get("diagnosticInputHash").asText()).isEqualTo(diagnosticInputHash);
        assertThat(countRows("diagnosis_diagnostic_runs")).isEqualTo(1);
        assertThat(countRowsWhere("diagnosis_outbox_events", "event_type = 'DiagnosticRunCompleted'"))
                .isEqualTo(1);

        JsonNode diagnosticRunCompletedPayload = singleOutboxPayload(
                "diagnosis_outbox_events",
                "DiagnosticRunCompleted");
        assertThat(diagnosticRunCompletedPayload.get("runId").asText()).isEqualTo(runId);
        assertThat(diagnosticRunCompletedPayload.get("diagnosticInputHash").asText())
                .isEqualTo(diagnosticInputHash);

        mockMvc.perform(get("/api/shipments/{id}/diagnostic-runs/{runId}", shipmentId, runId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());

        outboxRelayScheduler.processOutboxEvents();

        JsonNode latestVerdict = json(mockMvc.perform(get("/api/shipments/{id}/verdicts/latest", shipmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnosticRunId").value(runId))
                .andExpect(jsonPath("$.evidencePackageId").value(evidencePackageId))
                .andExpect(jsonPath("$.verdictType").value("NO_BREACH"))
                .andExpect(jsonPath("$.attributions.length()").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString());
        String verdictId = latestVerdict.get("verdictId").asText();

        mockMvc.perform(get("/api/shipments/{id}/verdicts/{verdictId}", shipmentId, verdictId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());

        assertThat(countRows("diagnosis_verdicts")).isEqualTo(1);
        assertThat(countRows("diagnosis_responsibility_attributions")).isEqualTo(1);

        IssueVerdictService.VerdictIssuanceResult duplicateResult =
                issueVerdictService.issueVerdict(commandFrom(diagnosticRunCompletedPayload));

        assertThat(duplicateResult.issued()).isFalse();
        assertThat(duplicateResult.duplicateDelivery()).isTrue();
        assertThat(duplicateResult.verdict().verdictId().toString()).isEqualTo(verdictId);
        assertThat(countRows("diagnosis_verdicts")).isEqualTo(1);
        assertThat(countRows("diagnosis_responsibility_attributions")).isEqualTo(1);
    }

    private JsonNode createContractSnapshot(String token, String shipmentId, String supplierId) throws Exception {
        String response = mockMvc.perform(post("/api/shipments/{id}/contract-snapshots", shipmentId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "terms": [
                                    {
                                      "termType": "TEMPERATURE_RANGE",
                                      "sourceLabel": "Master cold-chain agreement",
                                      "description": "Shipment must remain between 2C and 8C.",
                                      "minimumTemperatureCelsius": 2.0,
                                      "maximumTemperatureCelsius": 8.0,
                                      "clauseReference": "MSA-4.1"
                                    },
                                    {
                                      "termType": "MAX_EXCURSION_DURATION",
                                      "sourceLabel": "Master cold-chain agreement",
                                      "description": "Temperature excursions may not exceed thirty minutes.",
                                      "maxExcursionDuration": "PT30M",
                                      "clauseReference": "MSA-4.2"
                                    },
                                    {
                                      "termType": "RESPONSIBLE_PARTY_RULE",
                                      "sourceLabel": "Master cold-chain agreement",
                                      "description": "Supplier is responsible before carrier handoff.",
                                      "responsiblePartyType": "SUPPLIER",
                                      "responsibleParticipantId": "%s",
                                      "clauseReference": "MSA-5.1"
                                    }
                                  ]
                                }
                                """.formatted(supplierId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.snapshotId", notNullValue()))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.terms.length()").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response);
    }

    private JsonNode createEvidencePackage(String token, String shipmentId, String contractSnapshotId) throws Exception {
        String response = mockMvc.perform(post("/api/shipments/{id}/evidence-packages", shipmentId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "contractSnapshotId": "%s",
                                  "diagnosisPolicyVersion": "DIAGNOSIS_POLICY_V1",
                                  "from": "2026-05-30T07:55:00Z",
                                  "to": "2026-05-30T08:45:00Z"
                                }
                                """.formatted(contractSnapshotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.packageId", notNullValue()))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.policyVersionSet.qualityPolicyVersion").value("QUALITY_POLICY_V1"))
                .andExpect(jsonPath("$.policyVersionSet.diagnosisPolicyVersion").value("DIAGNOSIS_POLICY_V1"))
                .andExpect(jsonPath("$.manifestChecksum", notNullValue()))
                .andExpect(jsonPath("$.manifestItemCount").value(7))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response);
    }

    private JsonNode runDiagnosis(String token, String shipmentId, String evidencePackageId) throws Exception {
        String response = mockMvc.perform(post("/api/shipments/{id}/diagnostic-runs", shipmentId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "evidencePackageId": "%s",
                                  "diagnosisPolicyVersion": "DIAGNOSIS_POLICY_V1"
                                }
                                """.formatted(evidencePackageId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.runId", notNullValue()))
                .andExpect(jsonPath("$.diagnosticInputHash", notNullValue()))
                .andExpect(jsonPath("$.outcome").value("NO_BREACH"))
                .andExpect(jsonPath("$.ruleEvaluations.length()").value(4))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response);
    }

    private String importObservations(String token, String shipmentId) throws Exception {
        String csv = """
                occurred_at,temperature_c,source_reference
                2026-05-30T08:00:00Z,3.1,logger-a
                2026-05-30T08:15:00Z,3.4,logger-b
                """;
        String response = mockMvc.perform(multipart(
                                "/api/shipments/{id}/observations/import",
                                shipmentId)
                        .file(csvFile(csv))
                        .header("Authorization", bearer(token))
                        .header("Idempotency-Key", "sprint-three-import-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.normalizedRowCount").value(2))
                .andExpect(jsonPath("$.rejectedRowCount").value(0))
                .andExpect(jsonPath("$.duplicateRowCount").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response).get("batchId").asText();
    }

    private String login() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "admin@coldtrack.local",
                                  "password": "coldtrack-demo"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response).get("token").asText();
    }

    private String onboard(String token, String name, String role) throws Exception {
        String response = mockMvc.perform(post("/api/participants")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "role": "%s"}
                                """.formatted(name, role)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response).get("id").asText();
    }

    private String createShipment(String token, String supplierId) throws Exception {
        String trackingReference = "CT-S3-" + UUID.randomUUID();
        String response = mockMvc.perform(post("/api/shipments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "trackingReference": "%s",
                                  "origin": "Supplier warehouse",
                                  "destination": "Retail dock",
                                  "startingParticipantId": "%s",
                                  "custodyStartedAt": "2026-05-30T08:00:00Z"
                                }
                                """.formatted(trackingReference, supplierId)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json(response).get("id").asText();
    }

    private IssueVerdictService.DiagnosticRunCompletedCommand commandFrom(JsonNode payload) {
        return new IssueVerdictService.DiagnosticRunCompletedCommand(
                uuid(payload, "eventId"),
                uuid(payload, "tenantId"),
                uuid(payload, "actorId"),
                uuid(payload, "runId"),
                uuid(payload, "shipmentId"),
                uuid(payload, "evidencePackageId"),
                uuid(payload, "correlationId"),
                instant(payload, "occurredAt"),
                instant(payload, "recordedAt"),
                DiagnosisPolicyVersion.valueOf(payload.get("diagnosisPolicyVersion").asText()),
                DiagnosticInputHash.of(payload.get("diagnosticInputHash").asText()),
                DiagnosticOutcome.valueOf(payload.get("outcome").asText()),
                payload.get("ruleEvaluationCount").asInt());
    }

    private JsonNode singleOutboxPayload(String table, String eventType) throws Exception {
        String payload = jdbcTemplate.queryForObject(
                "SELECT payload FROM " + table + " WHERE event_type = ?",
                String.class,
                eventType);
        return json(payload);
    }

    private int countRows(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private int countRowsWhere(String table, String predicate) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + predicate, Integer.class);
    }

    private UUID uuid(JsonNode payload, String field) {
        return UUID.fromString(payload.get(field).asText());
    }

    private Instant instant(JsonNode payload, String field) {
        return Instant.parse(payload.get(field).asText());
    }

    private MockMultipartFile csvFile(String csv) {
        return new MockMultipartFile(
                "file",
                "observations.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode json(String value) throws Exception {
        return objectMapper.readTree(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
