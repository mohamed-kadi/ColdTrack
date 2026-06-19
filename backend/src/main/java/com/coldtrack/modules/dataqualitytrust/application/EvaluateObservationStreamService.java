package com.coldtrack.modules.dataqualitytrust.application;

import com.coldtrack.modules.dataqualitytrust.domain.DataQualityTrustOutbox;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessment;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessmentRepository;
import com.coldtrack.modules.dataqualitytrust.domain.QualityEvaluationInput;
import com.coldtrack.modules.dataqualitytrust.domain.QualityEvaluationResult;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicy;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyV1;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyVersion;
import com.coldtrack.shared.contracts.ObservationBatchQueryContract;
import com.coldtrack.shared.contracts.ObservationBatchSnapshot;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvaluateObservationStreamService {

    public static final String CONSUMER_NAME = "dataqualitytrust.ObservationBatchImported";

    private final ObservationBatchQueryContract observationBatchQueryContract;
    private final ProcessedEventRepository processedEventRepository;
    private final QualityAssessmentRepository qualityAssessmentRepository;
    private final DataQualityTrustOutbox dataQualityTrustOutbox;
    private final QualityPolicy qualityPolicy;

    @Autowired
    public EvaluateObservationStreamService(
            ObservationBatchQueryContract observationBatchQueryContract,
            ProcessedEventRepository processedEventRepository,
            QualityAssessmentRepository qualityAssessmentRepository,
            DataQualityTrustOutbox dataQualityTrustOutbox) {
        this(
                observationBatchQueryContract,
                processedEventRepository,
                qualityAssessmentRepository,
                dataQualityTrustOutbox,
                new QualityPolicyV1());
    }

    EvaluateObservationStreamService(
            ObservationBatchQueryContract observationBatchQueryContract,
            ProcessedEventRepository processedEventRepository,
            QualityAssessmentRepository qualityAssessmentRepository,
            DataQualityTrustOutbox dataQualityTrustOutbox,
            QualityPolicy qualityPolicy) {
        this.observationBatchQueryContract = observationBatchQueryContract;
        this.processedEventRepository = processedEventRepository;
        this.qualityAssessmentRepository = qualityAssessmentRepository;
        this.dataQualityTrustOutbox = dataQualityTrustOutbox;
        this.qualityPolicy = qualityPolicy;
    }

    @Transactional
    public EvaluationResult evaluateObservationStream(ObservationBatchImportedCommand command) {
        command.requireValid();
        if (!processedEventRepository.claim(command.tenantId(), CONSUMER_NAME, command.eventId(), Instant.now())) {
            return existingOrSkipped(command);
        }

        Optional<QualityAssessment> existing = qualityAssessmentRepository.findByBatchAndPolicyVersion(
                command.tenantId(),
                command.batchId(),
                qualityPolicy.version());
        if (existing.isPresent()) {
            return EvaluationResult.alreadyCompleted(existing.get().id());
        }

        ObservationBatchSnapshot snapshot = observationBatchQueryContract.getBatch(command.tenantId(), command.batchId())
                .orElseThrow(() -> new NoSuchElementException("Observation import batch not found"));
        validateSnapshot(command, snapshot);

        QualityEvaluationInput input = toInput(snapshot, qualityPolicy.version());
        QualityEvaluationResult evaluationResult = qualityPolicy.evaluate(input);
        QualityAssessment assessment = QualityAssessment.pending(
                snapshot.tenantId(),
                snapshot.shipmentId(),
                snapshot.batchId(),
                qualityPolicy.version());
        assessment.complete(
                evaluationResult,
                command.actorId(),
                command.correlationId(),
                command.eventId(),
                Instant.now());
        qualityAssessmentRepository.save(assessment);
        dataQualityTrustOutbox.append(assessment.pullDomainEvents());
        return EvaluationResult.completed(assessment.id());
    }

    private EvaluationResult existingOrSkipped(ObservationBatchImportedCommand command) {
        return qualityAssessmentRepository.findByBatchAndPolicyVersion(
                        command.tenantId(),
                        command.batchId(),
                        qualityPolicy.version())
                .map(assessment -> EvaluationResult.alreadyCompleted(assessment.id()))
                .orElseGet(EvaluationResult::duplicateSkipped);
    }

    private void validateSnapshot(ObservationBatchImportedCommand command, ObservationBatchSnapshot snapshot) {
        if (!command.tenantId().equals(snapshot.tenantId())
                || !command.shipmentId().equals(snapshot.shipmentId())
                || !command.batchId().equals(snapshot.batchId())) {
            throw new IllegalArgumentException("Observation batch snapshot does not match triggering event");
        }
    }

    private QualityEvaluationInput toInput(
            ObservationBatchSnapshot snapshot,
            QualityPolicyVersion policyVersion) {
        return new QualityEvaluationInput(
                snapshot.tenantId(),
                snapshot.shipmentId(),
                snapshot.batchId(),
                policyVersion,
                snapshot.rawFileChecksum(),
                snapshot.status(),
                snapshot.totalRowCount(),
                snapshot.normalizedRowCount(),
                snapshot.rejectedRowCount(),
                snapshot.duplicateRowCount(),
                snapshot.receivedAt(),
                snapshot.completedAt(),
                snapshot.rows().stream()
                        .map(row -> new QualityEvaluationInput.ImportRowInput(
                                row.importRowId(),
                                row.rowNumber(),
                                row.rawContent(),
                                row.occurredAtRaw(),
                                row.temperatureCelsiusRaw(),
                                row.sourceReference(),
                                row.outcome(),
                                row.rejectionReason(),
                                row.observationId()))
                        .toList(),
                snapshot.observations().stream()
                        .map(observation -> new QualityEvaluationInput.ObservationInput(
                                observation.observationId(),
                                observation.importRowId(),
                                observation.type(),
                                observation.temperatureCelsius(),
                                observation.source(),
                                observation.sourceReference(),
                                observation.occurredAt(),
                                observation.recordedAt()))
                        .toList());
    }

    public record ObservationBatchImportedCommand(
            UUID eventId,
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            UUID batchId,
            UUID correlationId,
            Instant occurredAt,
            Instant recordedAt) {

        void requireValid() {
            requireValue(eventId, "Triggering event id");
            requireValue(tenantId, "Tenant id");
            requireValue(actorId, "Actor id");
            requireValue(shipmentId, "Shipment id");
            requireValue(batchId, "Observation import batch id");
            requireValue(correlationId, "Correlation id");
            requireValue(occurredAt, "Event occurredAt");
            requireValue(recordedAt, "Event recordedAt");
        }

        private static <T> T requireValue(T value, String field) {
            if (value == null) {
                throw new IllegalArgumentException(field + " is required");
            }
            return value;
        }
    }

    public record EvaluationResult(
            UUID assessmentId,
            boolean completed,
            boolean duplicateDelivery) {

        static EvaluationResult completed(UUID assessmentId) {
            return new EvaluationResult(assessmentId, true, false);
        }

        static EvaluationResult alreadyCompleted(UUID assessmentId) {
            return new EvaluationResult(assessmentId, false, true);
        }

        static EvaluationResult duplicateSkipped() {
            return new EvaluationResult(null, false, true);
        }
    }
}
