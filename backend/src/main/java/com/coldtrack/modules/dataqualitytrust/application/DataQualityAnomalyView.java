package com.coldtrack.modules.dataqualitytrust.application;

import com.coldtrack.modules.dataqualitytrust.domain.AffectedReference;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record DataQualityAnomalyView(
        UUID anomalyId,
        String type,
        String affectedReferenceKind,
        UUID rowId,
        UUID observationId,
        Instant gapStart,
        Instant gapEnd,
        Duration gapDuration,
        String explanation) {

    public static DataQualityAnomalyView from(DataQualityAnomaly anomaly) {
        AffectedReference reference = anomaly.affectedReference();
        return new DataQualityAnomalyView(
                anomaly.id(),
                anomaly.type().name(),
                reference.kind().name(),
                reference.rowId(),
                reference.observationId(),
                reference.gapWindow() == null ? null : reference.gapWindow().start(),
                reference.gapWindow() == null ? null : reference.gapWindow().end(),
                reference.gapWindow() == null ? null : reference.gapWindow().duration(),
                anomaly.explanation());
    }
}
