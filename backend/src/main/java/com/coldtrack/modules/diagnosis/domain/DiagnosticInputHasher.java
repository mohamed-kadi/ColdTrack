package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

public final class DiagnosticInputHasher {

    private static final String CANONICAL_FORMAT_VERSION = "DIAGNOSTIC_INPUT_CANONICAL_V1";

    public DiagnosticInputHash hash(EvidencePackageSnapshot evidencePackage) {
        return hash(DiagnosticInput.from(evidencePackage));
    }

    public DiagnosticInputHash hash(DiagnosticInput input) {
        return DiagnosticInputHash.of(sha256(canonicalRepresentation(input)));
    }

    public String canonicalRepresentation(EvidencePackageSnapshot evidencePackage) {
        return canonicalRepresentation(DiagnosticInput.from(evidencePackage));
    }

    public String canonicalRepresentation(DiagnosticInput input) {
        DiagnosticInput requiredInput = Objects.requireNonNull(input, "Diagnostic input is required");
        StringBuilder builder = new StringBuilder();
        appendField(builder, "formatVersion", CANONICAL_FORMAT_VERSION);
        appendField(builder, "evidencePackageId", requiredInput.evidencePackageId().toString());
        appendField(builder, "tenantId", requiredInput.tenantId().toString());
        appendField(builder, "shipmentId", requiredInput.shipmentId().toString());
        appendField(builder, "evidencePackageVersion", Integer.toString(requiredInput.evidencePackageVersion()));
        appendField(builder, "contractSnapshotId", requiredInput.contractSnapshotId().toString());
        appendField(builder, "contractSnapshotVersion",
                Integer.toString(requiredInput.policyVersionSet().contractSnapshotVersion()));
        appendField(builder, "qualityPolicyVersion", requiredInput.policyVersionSet().qualityPolicyVersion());
        appendField(builder, "evidenceManifestPolicyVersion",
                requiredInput.policyVersionSet().evidenceManifestPolicyVersion());
        appendField(builder, "diagnosisPolicyVersion", requiredInput.policyVersionSet().diagnosisPolicyVersion());
        appendField(builder, "manifestChecksum", requiredInput.manifestChecksum());
        appendField(builder, "manifestItemCount", Integer.toString(requiredInput.manifestItemCount()));
        appendField(builder, "sealedAt", requiredInput.sealedAt().toString());
        appendReferences(builder, requiredInput.evidenceReferences());
        return builder.toString();
    }

    private void appendReferences(StringBuilder builder, List<DiagnosticEvidenceReference> references) {
        appendField(builder, "evidenceReferenceCount", Integer.toString(references.size()));
        for (DiagnosticEvidenceReference reference : references) {
            appendField(builder, "sourceModule", reference.sourceModule());
            appendField(builder, "referenceType", reference.referenceType());
            appendField(builder, "referenceVersion", reference.referenceVersion() == null ? "" : reference.referenceVersion());
            appendField(builder, "referenceId", reference.referenceId());
            appendField(builder, "contentHash", reference.contentHash());
        }
    }

    private void appendField(StringBuilder builder, String fieldName, String value) {
        String safeValue = value == null ? "" : value;
        builder.append(fieldName.length())
                .append(':')
                .append(fieldName)
                .append('=')
                .append(safeValue.length())
                .append(':')
                .append(safeValue)
                .append(';');
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
