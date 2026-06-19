package com.coldtrack.modules.dataqualitytrust.presentation.messaging;

import com.coldtrack.modules.dataqualitytrust.application.EvaluateObservationStreamService;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ObservationBatchImportedListener {

    private static final String SOURCE_TABLE = "observationsinspections_outbox_events";
    private static final String EVENT_TYPE = "ObservationBatchImported";
    private static final int EVENT_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final EvaluateObservationStreamService evaluateObservationStreamService;

    public ObservationBatchImportedListener(
            ObjectMapper objectMapper,
            EvaluateObservationStreamService evaluateObservationStreamService) {
        this.objectMapper = objectMapper;
        this.evaluateObservationStreamService = evaluateObservationStreamService;
    }

    @EventListener
    public void on(RelayedOutboxEvent event) {
        if (!isObservationBatchImported(event)) {
            return;
        }
        ObservationBatchImportedPayload payload =
                ObservationBatchImportedPayload.fromJson(objectMapper, event.payload());
        evaluateObservationStreamService.evaluateObservationStream(payload.toCommand(event));
    }

    private boolean isObservationBatchImported(RelayedOutboxEvent event) {
        return SOURCE_TABLE.equals(event.sourceTable())
                && EVENT_TYPE.equals(event.eventType())
                && EVENT_VERSION == event.eventVersion();
    }
}
