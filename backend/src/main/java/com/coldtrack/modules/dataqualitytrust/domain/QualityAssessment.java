package com.coldtrack.modules.dataqualitytrust.domain;

import com.coldtrack.modules.dataqualitytrust.domain.events.DataQualityAnomalyDetected;
import com.coldtrack.modules.dataqualitytrust.domain.events.QualityAssessmentCompleted;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class QualityAssessment {

    private final UUID id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final UUID batchId;
    private final QualityPolicyVersion policyVersion;
    private QualityAssessmentStatus status;
    private ConfidenceScore confidenceScore;
    private ScoreBreakdown scoreBreakdown;
    private Instant evaluatedAt;
    private final List<DataQualityAnomaly> anomalies;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private QualityAssessment(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion,
            QualityAssessmentStatus status,
            ConfidenceScore confidenceScore,
            ScoreBreakdown scoreBreakdown,
            Instant evaluatedAt,
            List<DataQualityAnomaly> anomalies) {
        this.id = requireValue(id, "Quality assessment id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.batchId = requireValue(batchId, "Observation import batch id");
        this.policyVersion = requireValue(policyVersion, "Quality policy version");
        this.status = requireValue(status, "Quality assessment status");
        this.confidenceScore = confidenceScore;
        this.scoreBreakdown = scoreBreakdown;
        this.evaluatedAt = evaluatedAt;
        this.anomalies = new ArrayList<>(anomalies == null ? List.of() : anomalies);
        validateCompletionState();
        validateAnomalyOwnership();
    }

    public static QualityAssessment pending(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion) {
        return new QualityAssessment(
                UUID.randomUUID(),
                tenantId,
                shipmentId,
                batchId,
                policyVersion,
                QualityAssessmentStatus.PENDING,
                null,
                null,
                null,
                List.of());
    }

    public static QualityAssessment rehydrate(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion,
            QualityAssessmentStatus status,
            ConfidenceScore confidenceScore,
            ScoreBreakdown scoreBreakdown,
            Instant evaluatedAt,
            List<DataQualityAnomaly> anomalies) {
        return new QualityAssessment(
                id,
                tenantId,
                shipmentId,
                batchId,
                policyVersion,
                status,
                confidenceScore,
                scoreBreakdown,
                evaluatedAt,
                anomalies);
    }

    public void complete(
            QualityEvaluationResult result,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            Instant evaluatedAt) {
        requireMutable();
        requireValue(result, "Quality evaluation result");
        if (result.policyVersion() != policyVersion) {
            throw new IllegalArgumentException("Quality evaluation result policy version must match assessment policy version");
        }
        this.confidenceScore = result.confidenceScore();
        this.scoreBreakdown = result.scoreBreakdown();
        this.evaluatedAt = requireValue(evaluatedAt, "Evaluated timestamp");
        this.anomalies.clear();
        this.anomalies.addAll(result.anomalies());
        validateAnomalyOwnership();
        this.status = QualityAssessmentStatus.COMPLETED;

        for (DataQualityAnomaly anomaly : anomalies) {
            domainEvents.add(DataQualityAnomalyDetected.now(
                    id,
                    tenantId,
                    requireValue(actorId, "Actor id"),
                    requireValue(correlationId, "Correlation id"),
                    causationId,
                    shipmentId,
                    batchId,
                    policyVersion,
                    anomaly,
                    evaluatedAt));
        }
        domainEvents.add(QualityAssessmentCompleted.now(
                id,
                tenantId,
                requireValue(actorId, "Actor id"),
                requireValue(correlationId, "Correlation id"),
                causationId,
                shipmentId,
                batchId,
                policyVersion,
                confidenceScore,
                scoreBreakdown,
                result.anomalyCountsByType(),
                evaluatedAt));
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public UUID id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public UUID batchId() {
        return batchId;
    }

    public QualityPolicyVersion policyVersion() {
        return policyVersion;
    }

    public QualityAssessmentStatus status() {
        return status;
    }

    public ConfidenceScore confidenceScore() {
        return confidenceScore;
    }

    public ScoreBreakdown scoreBreakdown() {
        return scoreBreakdown;
    }

    public Instant evaluatedAt() {
        return evaluatedAt;
    }

    public List<DataQualityAnomaly> anomalies() {
        return List.copyOf(anomalies);
    }

    private void requireMutable() {
        if (status == QualityAssessmentStatus.COMPLETED) {
            throw new IllegalStateException("Completed quality assessments are immutable");
        }
    }

    private void validateCompletionState() {
        if (status == QualityAssessmentStatus.COMPLETED
                && (confidenceScore == null || scoreBreakdown == null || evaluatedAt == null)) {
            throw new IllegalArgumentException("Completed quality assessments require score, breakdown, and evaluated timestamp");
        }
        if (status == QualityAssessmentStatus.PENDING
                && (confidenceScore != null || scoreBreakdown != null || evaluatedAt != null || !anomalies.isEmpty())) {
            throw new IllegalArgumentException("Pending quality assessments cannot have completion data");
        }
    }

    private void validateAnomalyOwnership() {
        for (DataQualityAnomaly anomaly : anomalies) {
            requireValue(anomaly, "Data quality anomaly");
            if (!tenantId.equals(anomaly.tenantId())
                    || !shipmentId.equals(anomaly.shipmentId())
                    || !batchId.equals(anomaly.batchId())
                    || policyVersion != anomaly.policyVersion()) {
                throw new IllegalArgumentException("Anomaly must belong to the same assessment input and policy version");
            }
        }
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
