package com.coldtrack.modules.networktrust.domain;

import com.coldtrack.modules.networktrust.domain.events.ParticipantOnboarded;
import com.coldtrack.shared.events.DomainEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Participant {

    private final UUID id;
    private final UUID hubId;
    private final UUID tenantId;
    private final String name;
    private final ParticipantRole role;
    private final boolean active;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private Participant(UUID id, UUID hubId, UUID tenantId, String name, ParticipantRole role, boolean active) {
        this.id = id;
        this.hubId = hubId;
        this.tenantId = tenantId;
        this.name = requireName(name);
        this.role = requireRole(role);
        this.active = active;
    }

    public static Participant onboard(
            UUID hubId,
            UUID tenantId,
            String name,
            ParticipantRole role,
            UUID actorId,
            UUID correlationId) {
        Participant participant = new Participant(UUID.randomUUID(), hubId, tenantId, name, role, true);
        participant.domainEvents.add(ParticipantOnboarded.now(
                participant.id,
                participant.hubId,
                participant.tenantId,
                actorId,
                correlationId,
                participant.name,
                participant.role));
        return participant;
    }

    public static Participant rehydrate(
            UUID id,
            UUID hubId,
            UUID tenantId,
            String name,
            ParticipantRole role,
            boolean active) {
        return new Participant(id, hubId, tenantId, name, role, active);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public UUID id() {
        return id;
    }

    public UUID hubId() {
        return hubId;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public String name() {
        return name;
    }

    public ParticipantRole role() {
        return role;
    }

    public boolean active() {
        return active;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Participant name is required");
        }
        return name.trim();
    }

    private static ParticipantRole requireRole(ParticipantRole role) {
        if (role == null) {
            throw new IllegalArgumentException("Participant role is required");
        }
        return role;
    }
}
