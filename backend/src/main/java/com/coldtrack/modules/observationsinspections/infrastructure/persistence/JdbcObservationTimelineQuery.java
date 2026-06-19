package com.coldtrack.modules.observationsinspections.infrastructure.persistence;

import com.coldtrack.modules.observationsinspections.application.ObservationTimelinePage;
import com.coldtrack.modules.observationsinspections.application.ObservationTimelineQuery;
import com.coldtrack.modules.observationsinspections.application.ObservationView;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcObservationTimelineQuery implements ObservationTimelineQuery {

    private final JdbcTemplate jdbcTemplate;

    public JdbcObservationTimelineQuery(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public ObservationTimelinePage readByShipment(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int offset,
            int limit) {
        long totalCount = count(tenantId, shipmentId, from, to);
        List<ObservationView> observations = readObservations(tenantId, shipmentId, from, to, offset, limit);
        return new ObservationTimelinePage(
                shipmentId,
                from,
                to,
                page(offset, limit),
                limit,
                totalCount,
                offset + observations.size() < totalCount,
                observations);
    }

    private long count(UUID tenantId, UUID shipmentId, Instant from, Instant to) {
        Query query = timelineQuery(
                "SELECT COUNT(*) FROM observationsinspections_observations WHERE tenant_id = ? AND shipment_id = ?",
                tenantId,
                shipmentId,
                from,
                to);
        Long count = jdbcTemplate.queryForObject(query.sql(), Long.class, query.params().toArray());
        return count == null ? 0 : count;
    }

    private List<ObservationView> readObservations(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int offset,
            int limit) {
        Query query = timelineQuery(
                "SELECT observation_id, shipment_id, batch_id, import_row_id, type, temperature_c, source, "
                        + "source_reference, occurred_at, recorded_at "
                        + "FROM observationsinspections_observations WHERE tenant_id = ? AND shipment_id = ?",
                tenantId,
                shipmentId,
                from,
                to);
        String sql = query.sql() + " ORDER BY occurred_at ASC, observation_id ASC OFFSET ? LIMIT ?";
        List<Object> params = new ArrayList<>(query.params());
        params.add(offset);
        params.add(limit);

        return jdbcTemplate.query(
                sql,
                (resultSet, rowNum) -> new ObservationView(
                        resultSet.getObject("observation_id", UUID.class),
                        resultSet.getObject("shipment_id", UUID.class),
                        resultSet.getObject("batch_id", UUID.class),
                        resultSet.getObject("import_row_id", UUID.class),
                        resultSet.getString("type"),
                        resultSet.getBigDecimal("temperature_c"),
                        resultSet.getString("source"),
                        resultSet.getString("source_reference"),
                        resultSet.getTimestamp("occurred_at").toInstant(),
                        resultSet.getTimestamp("recorded_at").toInstant()),
                params.toArray());
    }

    private Query timelineQuery(String baseSql, UUID tenantId, UUID shipmentId, Instant from, Instant to) {
        String sql = baseSql;
        List<Object> params = new ArrayList<>();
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
        return new Query(sql, params);
    }

    private int page(int offset, int limit) {
        return limit <= 0 ? 0 : offset / limit;
    }

    private record Query(String sql, List<Object> params) {
    }
}
