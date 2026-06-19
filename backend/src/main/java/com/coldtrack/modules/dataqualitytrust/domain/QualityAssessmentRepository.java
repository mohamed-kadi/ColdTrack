package com.coldtrack.modules.dataqualitytrust.domain;

import java.util.Optional;
import java.util.UUID;

public interface QualityAssessmentRepository {

    void save(QualityAssessment assessment);

    Optional<QualityAssessment> findByBatchAndPolicyVersion(
            UUID tenantId,
            UUID batchId,
            QualityPolicyVersion policyVersion);

    Optional<QualityAssessment> findById(UUID tenantId, UUID assessmentId);

    Optional<QualityAssessment> findLatestByShipment(UUID tenantId, UUID shipmentId);
}
