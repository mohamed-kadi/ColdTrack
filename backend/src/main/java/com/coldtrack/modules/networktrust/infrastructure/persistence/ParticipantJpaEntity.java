package com.coldtrack.modules.networktrust.infrastructure.persistence;

import com.coldtrack.modules.networktrust.domain.Participant;
import com.coldtrack.modules.networktrust.domain.ParticipantRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "networktrust_participants")
class ParticipantJpaEntity {

    @Id
    @Column(name = "participant_id")
    private UUID id;

    @Column(name = "hub_id", nullable = false)
    private UUID hubId;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "role", nullable = false)
    private String role;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ParticipantJpaEntity() {
    }

    ParticipantJpaEntity(Participant participant) {
        this.id = participant.id();
        this.hubId = participant.hubId();
        this.tenantId = participant.tenantId();
        this.name = participant.name();
        this.role = participant.role().name();
        this.active = participant.active();
        this.createdAt = Instant.now();
    }

    Participant toDomain() {
        return Participant.rehydrate(id, hubId, tenantId, name, ParticipantRole.valueOf(role), active);
    }
}
