package com.coldtrack.modules.diagnosis.domain;

public interface DiagnosisPolicy {

    DiagnosisPolicyVersion version();

    DiagnosticResult evaluate(DiagnosticInput input);
}
