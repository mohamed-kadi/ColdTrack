package com.coldtrack.modules.diagnosis.application;

import java.util.List;
import java.util.UUID;

public record VerdictPage(
        UUID shipmentId,
        int page,
        int size,
        boolean hasNext,
        List<VerdictView> verdicts) {

    public VerdictPage {
        verdicts = verdicts == null ? List.of() : List.copyOf(verdicts);
    }
}
