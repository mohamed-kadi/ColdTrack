package com.coldtrack.modules.dataqualitytrust.presentation.api;

import com.coldtrack.modules.dataqualitytrust.application.ShipmentDataQualityReportService;
import com.coldtrack.modules.dataqualitytrust.application.ShipmentDataQualityReportView;
import com.coldtrack.platform.auth.AuthenticatedUser;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/shipments/{id}/data-quality")
public class DataQualityController {

    private final ShipmentDataQualityReportService shipmentDataQualityReportService;

    public DataQualityController(ShipmentDataQualityReportService shipmentDataQualityReportService) {
        this.shipmentDataQualityReportService = shipmentDataQualityReportService;
    }

    @GetMapping
    public ShipmentDataQualityReportView getLatestReport(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId) {
        return shipmentDataQualityReportService.getLatestReport(user.tenantId(), shipmentId);
    }
}
