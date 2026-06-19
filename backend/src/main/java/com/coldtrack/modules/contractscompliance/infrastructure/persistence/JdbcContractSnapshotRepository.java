package com.coldtrack.modules.contractscompliance.infrastructure.persistence;

import com.coldtrack.modules.contractscompliance.domain.ContractClauseReference;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshot;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotId;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotRepository;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotTerm;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotVersion;
import com.coldtrack.modules.contractscompliance.domain.ContractTermId;
import com.coldtrack.modules.contractscompliance.domain.ContractTermType;
import com.coldtrack.modules.contractscompliance.domain.MaxExcursionDuration;
import com.coldtrack.modules.contractscompliance.domain.ResponsiblePartyRule;
import com.coldtrack.modules.contractscompliance.domain.TemperatureRange;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcContractSnapshotRepository implements ContractSnapshotRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcContractSnapshotRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void append(ContractSnapshot snapshot) {
        jdbcTemplate.update(
                "INSERT INTO contractscompliance_contract_snapshots "
                        + "(snapshot_id, tenant_id, shipment_id, version, status, superseded_snapshot_id, "
                        + "actor_id, correlation_id, captured_at) "
                        + "VALUES (?, ?, ?, ?, 'CAPTURED', ?, ?, ?, ?)",
                snapshot.id().value(),
                snapshot.tenantId(),
                snapshot.shipmentId(),
                snapshot.version().value(),
                snapshot.supersededSnapshotId() == null ? null : snapshot.supersededSnapshotId().value(),
                snapshot.actorId(),
                snapshot.correlationId(),
                Timestamp.from(snapshot.capturedAt()));

        snapshot.terms().forEach(term -> appendTerm(snapshot, term));
    }

    @Override
    public Optional<ContractSnapshot> readById(UUID tenantId, ContractSnapshotId snapshotId) {
        return jdbcTemplate.query(
                        "SELECT snapshot_id, tenant_id, shipment_id, version, superseded_snapshot_id, actor_id, "
                                + "correlation_id, captured_at "
                                + "FROM contractscompliance_contract_snapshots "
                                + "WHERE tenant_id = ? AND snapshot_id = ?",
                        (resultSet, rowNum) -> mapSnapshot(resultSet),
                        tenantId,
                        snapshotId.value())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<ContractSnapshot> readLatestForShipment(UUID tenantId, UUID shipmentId) {
        return jdbcTemplate.query(
                        "SELECT snapshot_id, tenant_id, shipment_id, version, superseded_snapshot_id, actor_id, "
                                + "correlation_id, captured_at "
                                + "FROM contractscompliance_contract_snapshots "
                                + "WHERE tenant_id = ? AND shipment_id = ? "
                                + "ORDER BY version DESC LIMIT 1",
                        (resultSet, rowNum) -> mapSnapshot(resultSet),
                        tenantId,
                        shipmentId)
                .stream()
                .findFirst();
    }

    @Override
    public List<ContractSnapshot> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit) {
        return jdbcTemplate.query(
                "SELECT snapshot_id, tenant_id, shipment_id, version, superseded_snapshot_id, actor_id, "
                        + "correlation_id, captured_at "
                        + "FROM contractscompliance_contract_snapshots "
                        + "WHERE tenant_id = ? AND shipment_id = ? "
                        + "ORDER BY version DESC OFFSET ? LIMIT ?",
                (resultSet, rowNum) -> mapSnapshot(resultSet),
                tenantId,
                shipmentId,
                offset,
                limit);
    }

    private void appendTerm(ContractSnapshot snapshot, ContractSnapshotTerm term) {
        jdbcTemplate.update(
                "INSERT INTO contractscompliance_contract_snapshot_terms "
                        + "(term_id, tenant_id, snapshot_id, term_type, source_label, description, "
                        + "minimum_temperature_c, maximum_temperature_c, max_excursion_duration_seconds, "
                        + "responsible_party_type, responsible_party_reference, contract_clause_reference, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                term.id().value(),
                snapshot.tenantId(),
                snapshot.id().value(),
                term.type().name(),
                term.sourceLabel(),
                term.description(),
                term.temperatureRange() == null ? null : term.temperatureRange().minimumTemperatureCelsius(),
                term.temperatureRange() == null ? null : term.temperatureRange().maximumTemperatureCelsius(),
                term.maxExcursionDuration() == null ? null : Math.toIntExact(term.maxExcursionDuration().value().getSeconds()),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().partyType().name(),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().participantId(),
                term.clauseReference() == null ? null : term.clauseReference().value(),
                Timestamp.from(snapshot.capturedAt()));
    }

    private ContractSnapshot mapSnapshot(ResultSet resultSet) throws SQLException {
        ContractSnapshotId snapshotId = ContractSnapshotId.of(resultSet.getObject("snapshot_id", UUID.class));
        UUID tenantId = resultSet.getObject("tenant_id", UUID.class);
        return ContractSnapshot.rehydrate(
                snapshotId,
                tenantId,
                resultSet.getObject("shipment_id", UUID.class),
                ContractSnapshotVersion.of(resultSet.getInt("version")),
                snapshotIdOrNull(resultSet, "superseded_snapshot_id"),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getTimestamp("captured_at").toInstant(),
                readTerms(tenantId, snapshotId));
    }

    private List<ContractSnapshotTerm> readTerms(UUID tenantId, ContractSnapshotId snapshotId) {
        return jdbcTemplate.query(
                "SELECT term_id, term_type, source_label, description, minimum_temperature_c, maximum_temperature_c, "
                        + "max_excursion_duration_seconds, responsible_party_type, responsible_party_reference, "
                        + "contract_clause_reference "
                        + "FROM contractscompliance_contract_snapshot_terms "
                        + "WHERE tenant_id = ? AND snapshot_id = ? "
                        + "ORDER BY term_type ASC, term_id ASC",
                (resultSet, rowNum) -> mapTerm(resultSet),
                tenantId,
                snapshotId.value());
    }

    private ContractSnapshotTerm mapTerm(ResultSet resultSet) throws SQLException {
        ContractTermType type = ContractTermType.valueOf(resultSet.getString("term_type"));
        return ContractSnapshotTerm.rehydrate(
                ContractTermId.of(resultSet.getObject("term_id", UUID.class)),
                type,
                resultSet.getString("source_label"),
                resultSet.getString("description"),
                temperatureRangeOrNull(resultSet),
                maxExcursionDurationOrNull(resultSet),
                responsiblePartyRuleOrNull(resultSet),
                type == ContractTermType.HANDLING_REQUIREMENT ? resultSet.getString("description") : null,
                clauseReferenceOrNull(resultSet.getString("contract_clause_reference")));
    }

    private TemperatureRange temperatureRangeOrNull(ResultSet resultSet) throws SQLException {
        java.math.BigDecimal minimum = resultSet.getBigDecimal("minimum_temperature_c");
        java.math.BigDecimal maximum = resultSet.getBigDecimal("maximum_temperature_c");
        return minimum == null && maximum == null ? null : TemperatureRange.of(minimum, maximum);
    }

    private MaxExcursionDuration maxExcursionDurationOrNull(ResultSet resultSet) throws SQLException {
        int seconds = resultSet.getInt("max_excursion_duration_seconds");
        return resultSet.wasNull() ? null : MaxExcursionDuration.of(Duration.ofSeconds(seconds));
    }

    private ResponsiblePartyRule responsiblePartyRuleOrNull(ResultSet resultSet) throws SQLException {
        String partyType = resultSet.getString("responsible_party_type");
        if (partyType == null) {
            return null;
        }
        UUID participantId = resultSet.getObject("responsible_party_reference", UUID.class);
        ResponsiblePartyRule.PartyType parsedType = ResponsiblePartyRule.PartyType.valueOf(partyType);
        return participantId == null
                ? ResponsiblePartyRule.forPartyType(parsedType)
                : ResponsiblePartyRule.forParticipant(parsedType, participantId);
    }

    private ContractClauseReference clauseReferenceOrNull(String value) {
        return value == null ? null : ContractClauseReference.of(value);
    }

    private ContractSnapshotId snapshotIdOrNull(ResultSet resultSet, String columnName) throws SQLException {
        UUID value = resultSet.getObject(columnName, UUID.class);
        return value == null ? null : ContractSnapshotId.of(value);
    }
}
