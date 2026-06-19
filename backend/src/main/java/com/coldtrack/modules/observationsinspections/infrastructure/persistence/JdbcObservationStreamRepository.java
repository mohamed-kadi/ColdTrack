package com.coldtrack.modules.observationsinspections.infrastructure.persistence;

import com.coldtrack.modules.observationsinspections.domain.Observation;
import com.coldtrack.modules.observationsinspections.domain.ObservationSourceFactKey;
import com.coldtrack.modules.observationsinspections.domain.ObservationStreamRepository;
import com.coldtrack.modules.observationsinspections.domain.SourceReference;
import com.coldtrack.modules.observationsinspections.domain.TemperatureCelsius;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcObservationStreamRepository implements ObservationStreamRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcObservationStreamRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void append(Observation observation) {
        jdbcTemplate.update(
                "INSERT INTO observationsinspections_observations "
                        + "(observation_id, tenant_id, shipment_id, batch_id, import_row_id, type, payload, "
                        + "temperature_c, source, source_reference, occurred_at, recorded_at, superseded_observation_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)",
                observation.id(),
                observation.tenantId(),
                observation.shipmentId(),
                observation.batchId(),
                observation.importRowId(),
                observation.type().name(),
                temperaturePayload(observation),
                observation.temperatureCelsius().value(),
                observation.source().name(),
                observation.sourceReference() == null ? null : observation.sourceReference().value(),
                Timestamp.from(observation.occurredAt()),
                Timestamp.from(observation.recordedAt()),
                observation.supersededObservationId());
    }

    @Override
    public Optional<Observation> readById(UUID tenantId, UUID observationId) {
        return jdbcTemplate.query(
                        "SELECT observation_id, tenant_id, shipment_id, batch_id, import_row_id, temperature_c, "
                                + "source_reference, occurred_at, recorded_at, superseded_observation_id "
                                + "FROM observationsinspections_observations "
                                + "WHERE tenant_id = ? AND observation_id = ?",
                        (resultSet, rowNum) -> mapObservation(resultSet),
                        tenantId,
                        observationId)
                .stream()
                .findFirst();
    }

    @Override
    public Set<ObservationSourceFactKey> readExistingSourceFactKeys(
            UUID tenantId,
            UUID shipmentId,
            Set<ObservationSourceFactKey> sourceFactKeys) {
        if (sourceFactKeys == null || sourceFactKeys.isEmpty()) {
            return Set.of();
        }

        Set<ObservationSourceFactKey> existing = new HashSet<>();
        for (ObservationSourceFactKey key : sourceFactKeys) {
            Boolean found = jdbcTemplate.query(
                            "SELECT TRUE FROM observationsinspections_observations "
                                    + "WHERE tenant_id = ? AND shipment_id = ? AND occurred_at = ? AND source_reference = ? "
                                    + "LIMIT 1",
                            (resultSet, rowNum) -> Boolean.TRUE,
                            tenantId,
                            shipmentId,
                            Timestamp.from(key.occurredAt()),
                            key.sourceReference().value())
                    .stream()
                    .findFirst()
                    .orElse(Boolean.FALSE);
            if (Boolean.TRUE.equals(found)) {
                existing.add(key);
            }
        }
        return Set.copyOf(existing);
    }

    @Override
    public List<Observation> readByShipment(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int offset,
            int limit) {
        List<Object> params = new ArrayList<>();
        String sql = "SELECT observation_id, tenant_id, shipment_id, batch_id, import_row_id, temperature_c, "
                + "source_reference, occurred_at, recorded_at, superseded_observation_id "
                + "FROM observationsinspections_observations "
                + "WHERE tenant_id = ? AND shipment_id = ?";
        params.add(tenantId);
        params.add(shipmentId);
        if (from != null) {
            sql += " AND occurred_at >= ?";
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            sql += " AND occurred_at <= ?";
            params.add(Timestamp.from(to));
        }
        sql += " ORDER BY occurred_at ASC, observation_id ASC OFFSET ? LIMIT ?";
        params.add(offset);
        params.add(limit);

        return jdbcTemplate.query(sql, (resultSet, rowNum) -> mapObservation(resultSet), params.toArray());
    }

    static Observation mapObservation(ResultSet resultSet) throws SQLException {
        return Observation.rehydrate(
                resultSet.getObject("observation_id", UUID.class),
                resultSet.getObject("tenant_id", UUID.class),
                resultSet.getObject("shipment_id", UUID.class),
                resultSet.getObject("batch_id", UUID.class),
                resultSet.getObject("import_row_id", UUID.class),
                TemperatureCelsius.of(resultSet.getBigDecimal("temperature_c")),
                SourceReference.ofNullable(resultSet.getString("source_reference")),
                resultSet.getTimestamp("occurred_at").toInstant(),
                resultSet.getTimestamp("recorded_at").toInstant(),
                resultSet.getObject("superseded_observation_id", UUID.class));
    }

    private String temperaturePayload(Observation observation) {
        return "{\"temperatureCelsius\":" + observation.temperatureCelsius().value().toPlainString() + "}";
    }
}
