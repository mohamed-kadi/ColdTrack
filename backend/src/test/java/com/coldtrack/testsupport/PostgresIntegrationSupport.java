package com.coldtrack.testsupport;

import com.coldtrack.ColdTrackApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "coldtrack.outbox.relay.fixed-delay-ms=600000")
@AutoConfigureMockMvc
@SpringJUnitConfig(classes = ColdTrackApplication.class)
public abstract class PostgresIntegrationSupport {

    static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRESQL.start();
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRESQL::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRESQL::getUsername);
        registry.add("spring.datasource.password", POSTGRESQL::getPassword);
    }

    @BeforeEach
    void cleanMutableTestData() {
        jdbcTemplate.execute("""
                TRUNCATE
                    diagnosis_outbox_events,
                    diagnosis_processed_events,
                    diagnosis_responsibility_attributions,
                    diagnosis_verdicts,
                    diagnosis_rule_evaluations,
                    diagnosis_diagnostic_runs,
                    evidence_outbox_events,
                    evidence_manifest_items,
                    evidence_packages,
                    contractscompliance_outbox_events,
                    contractscompliance_contract_snapshot_terms,
                    contractscompliance_contract_snapshots,
                    dataqualitytrust_outbox_events,
                    dataqualitytrust_processed_events,
                    dataqualitytrust_anomalies,
                    dataqualitytrust_quality_assessments,
                    observationsinspections_outbox_events,
                    observationsinspections_observations,
                    observationsinspections_import_rows,
                    observationsinspections_import_batches,
                    platform_idempotency_keys,
                    shipmentcustody_outbox_events,
                    shipmentcustody_custody_transfers,
                    shipmentcustody_shipments,
                    networktrust_outbox_events,
                    networktrust_participants
                RESTART IDENTITY CASCADE
                """);
    }
}
