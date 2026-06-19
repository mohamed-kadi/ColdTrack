package com.coldtrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.coldtrack.modules.identityaccess.domain.UserAccount;
import com.coldtrack.platform.auth.JwtService;
import com.coldtrack.platform.outbox.OutboxRelayScheduler;
import com.coldtrack.testsupport.PostgresIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

class SprintTwoApiIntegrationTest extends PostgresIntegrationSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxRelayScheduler outboxRelayScheduler;

    @Autowired
    private JwtService jwtService;

    @Test
    void importsObservationsBuildsQualityReportAndPreservesIdempotencyAndTenantIsolation() throws Exception {
        String token = login();
        String tenantBToken = jwtService.issue(new UserAccount(
                UUID.randomUUID(),
                UUID.fromString("00000000-0000-0000-0000-000000000099"),
                "tenant-b@coldtrack.local",
                "",
                true));
        String supplierId = onboard(token, "Sprint Two Supplier", "SUPPLIER");
        String shipmentId = createShipment(token, supplierId);
        String csv = """
                occurred_at,temperature_c,source_reference
                2026-05-30T08:00:00Z,2.4,logger-a
                ,2.5,logger-b
                2026-05-30T08:00:00Z,2.4,logger-a
                2026-05-30T07:50:00Z,2.6,logger-c
                2026-05-30T08:40:00Z,2.7,logger-d
                """;

        JsonNode importResult = json(mockMvc.perform(multipart(
                                "/api/shipments/{id}/observations/import",
                                shipmentId)
                        .file(csvFile(csv))
                        .header("Authorization", bearer(token))
                        .header("Idempotency-Key", "sprint-two-import-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.totalRowCount").value(5))
                .andExpect(jsonPath("$.normalizedRowCount").value(3))
                .andExpect(jsonPath("$.rejectedRowCount").value(1))
                .andExpect(jsonPath("$.duplicateRowCount").value(1))
                .andExpect(jsonPath("$.checksum", notNullValue()))
                .andReturn()
                .getResponse()
                .getContentAsString());
        String batchId = importResult.get("batchId").asText();

        mockMvc.perform(multipart("/api/shipments/{id}/observations/import", shipmentId)
                        .file(csvFile(csv))
                        .header("Authorization", bearer(token))
                        .header("Idempotency-Key", "sprint-two-import-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batchId));

        mockMvc.perform(multipart("/api/shipments/{id}/observations/import", shipmentId)
                        .file(csvFile(csv.replace("2.7", "3.1")))
                        .header("Authorization", bearer(token))
                        .header("Idempotency-Key", "sprint-two-import-1"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/shipments/{id}/observations", shipmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.observations.length()").value(3))
                .andExpect(jsonPath("$.observations[0].occurredAt").value("2026-05-30T07:50:00Z"))
                .andExpect(jsonPath("$.observations[1].occurredAt").value("2026-05-30T08:00:00Z"))
                .andExpect(jsonPath("$.observations[2].occurredAt").value("2026-05-30T08:40:00Z"));

        mockMvc.perform(get("/api/shipments/{id}/observations/imports/{batchId}", shipmentId, batchId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(5))
                .andExpect(jsonPath("$.rows[*].outcome", hasItem("REJECTED")))
                .andExpect(jsonPath("$.rows[*].outcome", hasItem("DUPLICATE")));

        assertThat(countUnprocessed("observationsinspections_outbox_events")).isEqualTo(4);
        assertThat(countRowsWithCompleteMetadata("observationsinspections_outbox_events")).isEqualTo(4);
        UUID batchImportedEventId = jdbcTemplate.queryForObject(
                "SELECT id FROM observationsinspections_outbox_events WHERE event_type = 'ObservationBatchImported'",
                UUID.class);

        outboxRelayScheduler.processOutboxEvents();

        mockMvc.perform(get("/api/shipments/{id}/data-quality", shipmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batchId))
                .andExpect(jsonPath("$.policyVersion").value("QUALITY_POLICY_V1"))
                .andExpect(jsonPath("$.confidenceScore").value(0.5))
                .andExpect(jsonPath("$.anomalyCount").value(4))
                .andExpect(jsonPath("$.anomalies[*].type", hasItem("MISSING_TIMESTAMP")))
                .andExpect(jsonPath("$.anomalies[*].type", hasItem("DUPLICATE_OBSERVATION")))
                .andExpect(jsonPath("$.anomalies[*].type", hasItem("UNORDERED_SEQUENCE")))
                .andExpect(jsonPath("$.anomalies[*].type", hasItem("MISSING_DATA_GAP")));

        assertThat(jdbcTemplate.queryForList(
                        "SELECT DISTINCT causation_id FROM dataqualitytrust_outbox_events",
                        UUID.class))
                .containsExactly(batchImportedEventId);
        assertThat(countRowsWithCompleteMetadata("dataqualitytrust_outbox_events")).isEqualTo(5);

        mockMvc.perform(get("/api/shipments/{id}/observations", shipmentId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/shipments/{id}/observations/imports/{batchId}", shipmentId, batchId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/shipments/{id}/data-quality", shipmentId)
                        .header("Authorization", bearer(tenantBToken)))
                .andExpect(status().isNotFound());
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
        String trackingReference = "CT-S2-" + UUID.randomUUID();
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

    private MockMultipartFile csvFile(String csv) {
        return new MockMultipartFile(
                "file",
                "observations.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
    }

    private int countUnprocessed(String table) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE processed_at IS NULL",
                Integer.class);
    }

    private int countRowsWithCompleteMetadata(String table) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE id IS NOT NULL "
                        + "AND aggregate_id IS NOT NULL "
                        + "AND event_type IS NOT NULL "
                        + "AND event_version = 1 "
                        + "AND tenant_id IS NOT NULL "
                        + "AND actor_id IS NOT NULL "
                        + "AND correlation_id IS NOT NULL "
                        + "AND payload IS NOT NULL "
                        + "AND occurred_at IS NOT NULL "
                        + "AND recorded_at IS NOT NULL",
                Integer.class);
    }

    private JsonNode json(String value) throws Exception {
        return objectMapper.readTree(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
