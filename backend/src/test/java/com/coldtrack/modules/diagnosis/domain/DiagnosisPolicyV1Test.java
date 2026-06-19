package com.coldtrack.modules.diagnosis.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiagnosisPolicyV1Test {

    private final DiagnosisPolicyV1 policy = new DiagnosisPolicyV1();

    @Test
    void evaluatesSameInputToSameResult() {
        DiagnosticInput input = DiagnosticInput.from(DiagnosticInputHasherTest.snapshot(List.of(
                DiagnosticInputHasherTest.contractItem(),
                DiagnosticInputHasherTest.qualityItem(),
                DiagnosticInputHasherTest.observationItem(),
                DiagnosticInputHasherTest.custodyItem())));

        DiagnosticResult first = policy.evaluate(input);
        DiagnosticResult second = policy.evaluate(input);

        assertThat(second).isEqualTo(first);
        assertThat(first.outcome()).isEqualTo(DiagnosticOutcome.NO_BREACH);
        assertThat(first.findings())
                .extracting(DiagnosticFinding::ruleId)
                .extracting(DiagnosticRuleId::value)
                .containsExactly(
                        "CONTRACT_SNAPSHOT_PRESENT",
                        "QUALITY_ASSESSMENT_PRESENT",
                        "OBSERVATION_SET_PRESENT",
                        "BREACH_EVIDENCE_PRESENT");
    }

    @Test
    void missingRequiredImmutableEvidenceIsInconclusive() {
        EvidencePackageSnapshot snapshotWithoutQuality = DiagnosticInputHasherTest.snapshot(List.of(
                DiagnosticInputHasherTest.contractItem(),
                DiagnosticInputHasherTest.observationItem(),
                DiagnosticInputHasherTest.custodyItem()));

        DiagnosticResult result = policy.evaluate(DiagnosticInput.from(snapshotWithoutQuality));

        assertThat(result.outcome()).isEqualTo(DiagnosticOutcome.INCONCLUSIVE);
        assertThat(result.findings())
                .anySatisfy(finding -> {
                    assertThat(finding.ruleId().value()).isEqualTo("QUALITY_ASSESSMENT_PRESENT");
                    assertThat(finding.result()).isEqualTo(DiagnosticRuleResult.INCONCLUSIVE);
                    assertThat(finding.evidenceReferences()).hasSize(1);
                    assertThat(finding.evidenceReferences().get(0).referenceType()).isEqualTo("EVIDENCE_PACKAGE");
                });
    }

    @Test
    void policyImplementationHasNoInjectedStateOrFrameworkAnnotations() {
        assertThat(DiagnosisPolicyV1.class.getDeclaredFields()).isEmpty();
        assertThat(DiagnosisPolicyV1.class.getAnnotations()).isEmpty();
        assertThat(DiagnosisPolicyV1.class.getDeclaredConstructors())
                .allSatisfy(constructor -> assertThat(constructor.getParameterCount()).isZero());
    }
}
