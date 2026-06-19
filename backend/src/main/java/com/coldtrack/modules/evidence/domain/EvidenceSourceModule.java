package com.coldtrack.modules.evidence.domain;

public enum EvidenceSourceModule {
    SHIPMENTCUSTODY("shipmentcustody"),
    NETWORKTRUST("networktrust"),
    OBSERVATIONSINSPECTIONS("observationsinspections"),
    DATAQUALITYTRUST("dataqualitytrust"),
    CONTRACTSCOMPLIANCE("contractscompliance"),
    EVIDENCE("evidence"),
    DIAGNOSIS("diagnosis");

    private final String value;

    EvidenceSourceModule(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
