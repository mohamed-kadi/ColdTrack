package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface QualityAssessmentQueryContract {

    Optional<QualityAssessmentSnapshot> getLatestCompletedAssessment(UUID tenantId, UUID shipmentId);

    Optional<QualityAssessmentSnapshot> getAssessment(UUID tenantId, UUID assessmentId);
}
