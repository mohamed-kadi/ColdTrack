package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosisOutbox;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicy;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyV1;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInput;
import com.coldtrack.modules.diagnosis.domain.DiagnosticResult;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.shared.contracts.EvidencePackageQueryContract;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunDiagnosisService {

    private final EvidencePackageQueryContract evidencePackageQueryContract;
    private final DiagnosticRunRepository diagnosticRunRepository;
    private final DiagnosisOutbox diagnosisOutbox;
    private final DiagnosticInputV2Assembler diagnosticInputV2Assembler;
    private final DiagnosisPolicyV1 diagnosisPolicyV1;

    public RunDiagnosisService(
            EvidencePackageQueryContract evidencePackageQueryContract,
            DiagnosticRunRepository diagnosticRunRepository,
            DiagnosisOutbox diagnosisOutbox,
            DiagnosticInputV2Assembler diagnosticInputV2Assembler) {
        this.evidencePackageQueryContract = evidencePackageQueryContract;
        this.diagnosticRunRepository = diagnosticRunRepository;
        this.diagnosisOutbox = diagnosisOutbox;
        this.diagnosticInputV2Assembler = diagnosticInputV2Assembler;
        this.diagnosisPolicyV1 = new DiagnosisPolicyV1();
    }

    @Transactional
    public DiagnosticRunView runDiagnosis(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            UUID evidencePackageId,
            String diagnosisPolicyVersion) {
        EvidencePackageSnapshot evidencePackage = evidencePackageQueryContract
                .getEvidencePackage(tenantId, evidencePackageId)
                .filter(snapshot -> snapshot.shipmentId().equals(shipmentId))
                .orElseThrow(() -> new NoSuchElementException("Evidence package not found"));

        DiagnosisPolicyVersion policyVersion = policyVersion(diagnosisPolicyVersion, evidencePackage);
        return diagnosticRunRepository
                .readByEvidencePackageAndPolicyVersion(tenantId, evidencePackage.packageId(), policyVersion)
                .map(DiagnosticRunView::from)
                .orElseGet(() -> createRun(tenantId, actorId, evidencePackage, policyVersion));
    }

    private DiagnosticRunView createRun(
            UUID tenantId,
            UUID actorId,
            EvidencePackageSnapshot evidencePackage,
            DiagnosisPolicyVersion policyVersion) {
        if (policyVersion == DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V2) {
            diagnosticInputV2Assembler.assemble(evidencePackage);
            throw new IllegalArgumentException(
                    "Diagnosis policy version DIAGNOSIS_POLICY_V2 is recognized but not implemented");
        }

        DiagnosticInput input = DiagnosticInput.from(evidencePackage);
        DiagnosisPolicy policy = policy(policyVersion);
        DiagnosticResult result = policy.evaluate(input);
        DiagnosticRun diagnosticRun = DiagnosticRun.complete(
                input,
                result,
                actorId,
                UUID.randomUUID(),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        List<DomainEvent> events = diagnosticRun.pullDomainEvents();
        diagnosticRunRepository.append(diagnosticRun);
        diagnosisOutbox.append(events);
        return DiagnosticRunView.from(diagnosticRun);
    }

    private DiagnosisPolicyVersion policyVersion(
            String requestedPolicyVersion,
            EvidencePackageSnapshot evidencePackage) {
        String policyVersion = requestedPolicyVersion == null || requestedPolicyVersion.isBlank()
                ? evidencePackage.policyVersionSet().diagnosisPolicyVersion()
                : requestedPolicyVersion.trim();
        DiagnosisPolicyVersion version = DiagnosisPolicyVersion.from(policyVersion);
        if (!version.name().equals(evidencePackage.policyVersionSet().diagnosisPolicyVersion())) {
            throw new IllegalArgumentException("Requested diagnosis policy version must match evidence package policy version");
        }
        return version;
    }

    private DiagnosisPolicy policy(DiagnosisPolicyVersion policyVersion) {
        return switch (policyVersion) {
            case DIAGNOSIS_POLICY_V1 -> diagnosisPolicyV1;
            case DIAGNOSIS_POLICY_V2 -> throw new IllegalArgumentException(
                    "Diagnosis policy version DIAGNOSIS_POLICY_V2 is recognized but not implemented");
        };
    }
}
