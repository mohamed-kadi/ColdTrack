package com.coldtrack.modules.observationsinspections.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ObservationNormalizerTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final Instant RECORDED_AT = Instant.parse("2026-05-30T08:00:00Z");

    private final ObservationNormalizer normalizer = new ObservationNormalizer();

    @Test
    void normalizesValidUtcTemperatureObservation() {
        ObservationNormalizationResult result = normalize(
                1,
                "2026-05-30T07:59:00Z",
                "2.45",
                "logger-a",
                Set.of());

        assertThat(result.importRow().outcome()).isEqualTo(ImportRowOutcome.NORMALIZED);
        assertThat(result.observation()).isNotNull();
        assertThat(result.observation().temperatureCelsius().value()).isEqualByComparingTo("2.45");
        assertThat(result.observation().occurredAt()).isEqualTo(Instant.parse("2026-05-30T07:59:00Z"));
        assertThat(result.sourceFactKey()).isEqualTo(ObservationSourceFactKey.from(result.observation()));
    }

    @Test
    void rejectsMissingMalformedNonUtcAndFutureTimestamps() {
        assertRejected("", "2.4", ImportRejectionReason.MISSING_TIMESTAMP);
        assertRejected("not-a-time", "2.4", ImportRejectionReason.MALFORMED_TIMESTAMP);
        assertRejected("2026-05-30T07:59:00+01:00", "2.4", ImportRejectionReason.MALFORMED_TIMESTAMP);
        assertRejected("2026-05-30T08:06:00Z", "2.4", ImportRejectionReason.FUTURE_TIMESTAMP);
    }

    @Test
    void rejectsMissingAndMalformedTemperatures() {
        assertRejected("2026-05-30T07:59:00Z", "", ImportRejectionReason.MISSING_TEMPERATURE);
        assertRejected("2026-05-30T07:59:00Z", "cold", ImportRejectionReason.MALFORMED_TEMPERATURE);
    }

    @Test
    void marksKnownSourceFactAsDuplicateWithoutAppendingObservation() {
        ObservationNormalizationResult first = normalize(
                1,
                "2026-05-30T07:59:00Z",
                "2.45",
                "logger-a",
                Set.of());

        ObservationNormalizationResult duplicate = normalize(
                2,
                "2026-05-30T07:59:00Z",
                "2.45",
                "logger-a",
                Set.of(first.sourceFactKey()));

        assertThat(duplicate.importRow().outcome()).isEqualTo(ImportRowOutcome.DUPLICATE);
        assertThat(duplicate.observation()).isNull();
        assertThat(duplicate.sourceFactKey()).isEqualTo(first.sourceFactKey());
    }

    @Test
    void requiresRecordedAtForRowsThatHaveAValidPhysicalTimestamp() {
        assertThatThrownBy(() -> normalizer.normalize(
                        TENANT_ID,
                        SHIPMENT_ID,
                        BATCH_ID,
                        1,
                        "raw",
                        "2026-05-30T07:59:00Z",
                        "2.4",
                        "logger-a",
                        null,
                        Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("RecordedAt");
    }

    private ObservationNormalizationResult normalize(
            int rowNumber,
            String occurredAtRaw,
            String temperatureRaw,
            String sourceReference,
            Set<ObservationSourceFactKey> knownFacts) {
        return normalizer.normalize(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                rowNumber,
                occurredAtRaw + "," + temperatureRaw + "," + sourceReference,
                occurredAtRaw,
                temperatureRaw,
                sourceReference,
                RECORDED_AT,
                knownFacts);
    }

    private void assertRejected(
            String occurredAtRaw,
            String temperatureRaw,
            ImportRejectionReason expectedReason) {
        ObservationNormalizationResult result = normalize(
                1,
                occurredAtRaw,
                temperatureRaw,
                "logger-a",
                Set.of());

        assertThat(result.importRow().outcome()).isEqualTo(ImportRowOutcome.REJECTED);
        assertThat(result.importRow().rejectionReason()).isEqualTo(expectedReason);
        assertThat(result.observation()).isNull();
    }
}
