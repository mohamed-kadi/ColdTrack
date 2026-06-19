package com.coldtrack.modules.contractscompliance.application;

import com.coldtrack.modules.contractscompliance.domain.ContractClauseReference;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshot;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotId;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotRepository;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotTerm;
import com.coldtrack.modules.contractscompliance.domain.ContractTermType;
import com.coldtrack.modules.contractscompliance.domain.ContractsComplianceOutbox;
import com.coldtrack.modules.contractscompliance.domain.MaxExcursionDuration;
import com.coldtrack.modules.contractscompliance.domain.ResponsiblePartyRule;
import com.coldtrack.modules.contractscompliance.domain.TemperatureRange;
import com.coldtrack.shared.contracts.ParticipantQueryContract;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateContractSnapshotService {

    private final ContractSnapshotRepository contractSnapshotRepository;
    private final ContractsComplianceOutbox contractsComplianceOutbox;
    private final ShipmentQueryContract shipmentQueryContract;
    private final ParticipantQueryContract participantQueryContract;

    public CreateContractSnapshotService(
            ContractSnapshotRepository contractSnapshotRepository,
            ContractsComplianceOutbox contractsComplianceOutbox,
            ShipmentQueryContract shipmentQueryContract,
            ParticipantQueryContract participantQueryContract) {
        this.contractSnapshotRepository = contractSnapshotRepository;
        this.contractsComplianceOutbox = contractsComplianceOutbox;
        this.shipmentQueryContract = shipmentQueryContract;
        this.participantQueryContract = participantQueryContract;
    }

    @Transactional
    public ContractSnapshotView createSnapshot(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            UUID supersededSnapshotId,
            List<ContractSnapshotTermCommand> terms) {
        requireShipment(tenantId, shipmentId);
        List<ContractSnapshotTerm> domainTerms = terms(tenantId, terms);
        ContractSnapshot snapshot = supersededSnapshotId == null
                ? captureFirst(tenantId, shipmentId, domainTerms, actorId)
                : supersede(tenantId, shipmentId, supersededSnapshotId, domainTerms, actorId);

        List<DomainEvent> events = snapshot.pullDomainEvents();
        contractSnapshotRepository.append(snapshot);
        contractsComplianceOutbox.append(events);
        return ContractSnapshotView.from(snapshot);
    }

    private ContractSnapshot captureFirst(
            UUID tenantId,
            UUID shipmentId,
            List<ContractSnapshotTerm> terms,
            UUID actorId) {
        contractSnapshotRepository.readLatestForShipment(tenantId, shipmentId)
                .ifPresent(snapshot -> {
                    throw new IllegalStateException("Contract snapshot supersession is required");
                });
        return ContractSnapshot.captureFirst(
                tenantId,
                shipmentId,
                terms,
                actorId,
                UUID.randomUUID(),
                Instant.now());
    }

    private ContractSnapshot supersede(
            UUID tenantId,
            UUID shipmentId,
            UUID supersededSnapshotId,
            List<ContractSnapshotTerm> terms,
            UUID actorId) {
        ContractSnapshot previous = contractSnapshotRepository
                .readById(tenantId, ContractSnapshotId.of(supersededSnapshotId))
                .filter(snapshot -> snapshot.shipmentId().equals(shipmentId))
                .orElseThrow(() -> new NoSuchElementException("Contract snapshot not found"));

        ContractSnapshot latest = contractSnapshotRepository.readLatestForShipment(tenantId, shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Contract snapshot not found"));
        if (!latest.id().equals(previous.id())) {
            throw new IllegalStateException("Only the latest contract snapshot can be superseded");
        }

        return ContractSnapshot.supersede(previous, terms, actorId, UUID.randomUUID(), Instant.now());
    }

    private List<ContractSnapshotTerm> terms(UUID tenantId, List<ContractSnapshotTermCommand> terms) {
        if (terms == null || terms.isEmpty()) {
            throw new IllegalArgumentException("At least one contract snapshot term is required");
        }
        return terms.stream()
                .map(term -> term(tenantId, term))
                .toList();
    }

    private ContractSnapshotTerm term(UUID tenantId, ContractSnapshotTermCommand term) {
        if (term == null) {
            throw new IllegalArgumentException("Contract snapshot term is required");
        }
        ContractTermType type = ContractTermType.valueOf(requireText(term.termType(), "Contract term type"));
        ContractClauseReference clauseReference = clauseReference(term.clauseReference());
        return switch (type) {
            case TEMPERATURE_RANGE -> ContractSnapshotTerm.temperatureRange(
                    term.sourceLabel(),
                    term.description(),
                    TemperatureRange.of(term.minimumTemperatureCelsius(), term.maximumTemperatureCelsius()),
                    clauseReference);
            case MAX_EXCURSION_DURATION -> ContractSnapshotTerm.maxExcursionDuration(
                    term.sourceLabel(),
                    term.description(),
                    MaxExcursionDuration.of(duration(term.maxExcursionDuration())),
                    clauseReference);
            case RESPONSIBLE_PARTY_RULE -> responsiblePartyRule(tenantId, term, clauseReference);
            case HANDLING_REQUIREMENT -> ContractSnapshotTerm.handlingRequirement(
                    term.sourceLabel(),
                    term.description(),
                    term.handlingRequirement() == null ? term.description() : term.handlingRequirement(),
                    clauseReference);
        };
    }

    private ContractSnapshotTerm responsiblePartyRule(
            UUID tenantId,
            ContractSnapshotTermCommand term,
            ContractClauseReference clauseReference) {
        ResponsiblePartyRule.PartyType partyType = ResponsiblePartyRule.PartyType.valueOf(
                requireText(term.responsiblePartyType(), "Responsible party type"));
        ResponsiblePartyRule rule = term.responsibleParticipantId() == null
                ? ResponsiblePartyRule.forPartyType(partyType)
                : ResponsiblePartyRule.forParticipant(partyType, term.responsibleParticipantId());
        if (rule.participantId() != null && !participantQueryContract.existsActive(tenantId, rule.participantId())) {
            throw new NoSuchElementException("Participant not found");
        }
        return ContractSnapshotTerm.responsiblePartyRule(
                term.sourceLabel(),
                term.description(),
                rule,
                clauseReference);
    }

    private void requireShipment(UUID tenantId, UUID shipmentId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (shipmentId == null || !shipmentQueryContract.exists(tenantId, shipmentId)) {
            throw new NoSuchElementException("Shipment not found");
        }
    }

    private Duration duration(String value) {
        try {
            return Duration.parse(requireText(value, "Maximum excursion duration"));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Maximum excursion duration must be an ISO-8601 duration", exception);
        }
    }

    private ContractClauseReference clauseReference(String value) {
        return value == null || value.isBlank() ? null : ContractClauseReference.of(value);
    }

    private String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    public record ContractSnapshotTermCommand(
            String termType,
            String sourceLabel,
            String description,
            java.math.BigDecimal minimumTemperatureCelsius,
            java.math.BigDecimal maximumTemperatureCelsius,
            String maxExcursionDuration,
            String responsiblePartyType,
            UUID responsibleParticipantId,
            String handlingRequirement,
            String clauseReference) {
    }
}
