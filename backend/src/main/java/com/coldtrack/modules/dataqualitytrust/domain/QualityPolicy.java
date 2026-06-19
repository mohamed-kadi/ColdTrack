package com.coldtrack.modules.dataqualitytrust.domain;

public interface QualityPolicy {

    QualityPolicyVersion version();

    QualityEvaluationResult evaluate(QualityEvaluationInput input);
}
