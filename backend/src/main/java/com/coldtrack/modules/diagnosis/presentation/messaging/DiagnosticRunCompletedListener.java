package com.coldtrack.modules.diagnosis.presentation.messaging;

import com.coldtrack.modules.diagnosis.application.IssueVerdictService;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class DiagnosticRunCompletedListener {

    private static final String SOURCE_TABLE = "diagnosis_outbox_events";
    private static final String EVENT_TYPE = "DiagnosticRunCompleted";
    private static final int EVENT_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final IssueVerdictService issueVerdictService;

    public DiagnosticRunCompletedListener(
            ObjectMapper objectMapper,
            IssueVerdictService issueVerdictService) {
        this.objectMapper = objectMapper;
        this.issueVerdictService = issueVerdictService;
    }

    @EventListener
    public void on(RelayedOutboxEvent event) {
        if (!isDiagnosticRunCompleted(event)) {
            return;
        }
        DiagnosticRunCompletedPayload payload =
                DiagnosticRunCompletedPayload.fromJson(objectMapper, event.payload());
        issueVerdictService.issueVerdict(payload.toCommand(event));
    }

    private boolean isDiagnosticRunCompleted(RelayedOutboxEvent event) {
        return SOURCE_TABLE.equals(event.sourceTable())
                && EVENT_TYPE.equals(event.eventType())
                && EVENT_VERSION == event.eventVersion();
    }
}
