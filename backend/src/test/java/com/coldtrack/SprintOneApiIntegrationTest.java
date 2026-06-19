package com.coldtrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;

import com.coldtrack.platform.outbox.OutboxRelayScheduler;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "coldtrack.outbox.relay.fixed-delay-ms=600000")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@SpringJUnitConfig(classes = {ColdTrackApplication.class, SprintOneApiIntegrationTest.CaptureConfiguration.class})
class SprintOneApiIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRESQL::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRESQL::getUsername);
        registry.add("spring.datasource.password", POSTGRESQL::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxRelayScheduler outboxRelayScheduler;

    @Autowired
    private RelayCapture relayCapture;

    @Test
    void completesSprintOneDemoFlowAndRelaysOutboxEvents() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Custody Console")));

        String token = login();
        String supplierId = onboard(token, "Supplier One", "SUPPLIER");
        String carrierId = onboard(token, "Carrier One", "CARRIER");

        JsonNode shipment = json(mockMvc.perform(post("/api/shipments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "trackingReference": "CT-E2E-001",
                                  "origin": "Supplier warehouse",
                                  "destination": "Retail dock",
                                  "startingParticipantId": "%s",
                                  "custodyStartedAt": "2026-05-30T08:00:00Z"
                                }
                                """.formatted(supplierId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"))
                .andReturn()
                .getResponse()
                .getContentAsString());
        String shipmentId = shipment.get("id").asText();

        mockMvc.perform(post("/api/shipments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "trackingReference": "CT-E2E-001",
                                  "origin": "Duplicate warehouse",
                                  "destination": "Duplicate dock",
                                  "startingParticipantId": "%s"
                                }
                                """.formatted(supplierId)))
                .andExpect(status().isConflict());
        assertThat(countUnprocessed("shipmentcustody_outbox_events")).isEqualTo(1);

        mockMvc.perform(post("/api/shipments/{id}/custody-transfers", shipmentId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "toParticipantId": "%s",
                                  "transferredAt": "2026-05-30T10:00:00Z"
                                }
                                """.formatted(carrierId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custodyTimeline.length()").value(2));

        mockMvc.perform(post("/api/shipments/{id}/complete", shipmentId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"completedAt": "2026-05-30T12:00:00Z"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/shipments/{id}", shipmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custodyTimeline[0].participantId").value(supplierId))
                .andExpect(jsonPath("$.custodyTimeline[0].endedAt").value("2026-05-30T10:00:00Z"))
                .andExpect(jsonPath("$.custodyTimeline[1].participantId").value(carrierId))
                .andExpect(jsonPath("$.custodyTimeline[1].endedAt").value("2026-05-30T12:00:00Z"));

        assertThat(countUnprocessed("networktrust_outbox_events")).isEqualTo(2);
        assertThat(countUnprocessed("shipmentcustody_outbox_events")).isEqualTo(3);

        outboxRelayScheduler.processOutboxEvents();

        assertThat(relayCapture.eventTypes()).contains(
                "ParticipantOnboarded",
                "ShipmentCreated",
                "CustodyTransferred",
                "ShipmentCompleted");
        assertThat(countUnprocessed("networktrust_outbox_events")).isZero();
        assertThat(countUnprocessed("shipmentcustody_outbox_events")).isZero();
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

    private int countUnprocessed(String table) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE processed_at IS NULL",
                Integer.class);
    }

    private JsonNode json(String value) throws Exception {
        return objectMapper.readTree(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    @TestConfiguration
    static class CaptureConfiguration {

        @Bean
        RelayCapture relayCapture() {
            return new RelayCapture();
        }
    }

    static class RelayCapture {

        private final List<String> eventTypes = new CopyOnWriteArrayList<>();

        @EventListener
        void capture(RelayedOutboxEvent event) {
            eventTypes.add(event.eventType());
        }

        List<String> eventTypes() {
            return List.copyOf(eventTypes);
        }
    }
}
