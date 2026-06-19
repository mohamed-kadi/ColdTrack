package com.coldtrack.modules.dataqualitytrust.application;

import com.coldtrack.modules.dataqualitytrust.domain.AffectedReference;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessment;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessmentRepository;
import com.coldtrack.shared.contracts.QualityAssessmentQueryContract;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentDataQualityReportService implements QualityAssessmentQueryContract {

    private final QualityAssessmentRepository qualityAssessmentRepository;
    private final ShipmentQueryContract shipmentQueryContract;

    public ShipmentDataQualityReportService(
            QualityAssessmentRepository qualityAssessmentRepository,
            ShipmentQueryContract shipmentQueryContract) {
        this.qualityAssessmentRepository = qualityAssessmentRepository;
        this.shipmentQueryContract = shipmentQueryContract;
    }

    @Transactional(readOnly = true)
    public ShipmentDataQualityReportView getLatestReport(UUID tenantId, UUID shipmentId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (shipmentId == null || !shipmentQueryContract.exists(tenantId, shipmentId)) {
            throw new NoSuchElementException("Shipment not found");
        }
        QualityAssessment assessment = qualityAssessmentRepository.findLatestByShipment(tenantId, shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Data quality assessment not found"));
        return ShipmentDataQualityReportView.from(assessment);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QualityAssessmentSnapshot> getLatestCompletedAssessment(UUID tenantId, UUID shipmentId) {
        if (tenantId == null || shipmentId == null || !shipmentQueryContract.exists(tenantId, shipmentId)) {
            return Optional.empty();
        }
        return qualityAssessmentRepository.findLatestByShipment(tenantId, shipmentId)
                .map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QualityAssessmentSnapshot> getAssessment(UUID tenantId, UUID assessmentId) {
        if (tenantId == null || assessmentId == null) {
            return Optional.empty();
        }
        return qualityAssessmentRepository.findById(tenantId, assessmentId)
                .map(this::toSnapshot);
    }

    private QualityAssessmentSnapshot toSnapshot(QualityAssessment assessment) {
        return new QualityAssessmentSnapshot(
                assessment.id(),
                assessment.tenantId(),
                assessment.shipmentId(),
                assessment.batchId(),
                assessment.policyVersion().name(),
                assessment.confidenceScore().value(),
                assessment.scoreBreakdown().baseScore(),
                assessment.scoreBreakdown().gapPenalty(),
                assessment.scoreBreakdown().unorderedPenalty(),
                assessment.scoreBreakdown().finalScore(),
                assessment.evaluatedAt(),
                assessment.anomalies().stream()
                        .map(this::toAnomalySnapshot)
                        .toList());
    }

    private QualityAssessmentSnapshot.QualityAnomalySnapshot toAnomalySnapshot(DataQualityAnomaly anomaly) {
        AffectedReference reference = anomaly.affectedReference();
        return new QualityAssessmentSnapshot.QualityAnomalySnapshot(
                anomaly.id(),
                anomaly.type().name(),
                reference.kind().name(),
                affectedReferenceId(reference),
                anomaly.explanation(),
                gapStart(reference),
                gapEnd(reference));
    }

    private String affectedReferenceId(AffectedReference reference) {
        return switch (reference.kind()) {
            case ROW -> reference.rowId().toString();
            case OBSERVATION -> reference.observationId().toString();
            case ROW_AND_OBSERVATION -> reference.rowId() + ":" + reference.observationId();
            case GAP_WINDOW -> reference.gapWindow().start() + "/" + reference.gapWindow().end();
        };
    }

    private Instant gapStart(AffectedReference reference) {
        return reference.gapWindow() == null ? null : reference.gapWindow().start();
    }

    private Instant gapEnd(AffectedReference reference) {
        return reference.gapWindow() == null ? null : reference.gapWindow().end();
    }
}
