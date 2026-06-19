package com.coldtrack.modules.shipmentcustody.infrastructure.persistence;

import com.coldtrack.modules.shipmentcustody.domain.Shipment;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaShipmentRepository implements ShipmentRepository {

    private final SpringDataShipmentRepository repository;

    public JpaShipmentRepository(SpringDataShipmentRepository repository) {
        this.repository = repository;
    }

    @Override
    public Shipment save(Shipment shipment) {
        ShipmentJpaEntity entity = repository.findById(shipment.id()).orElse(null);
        if (entity == null) {
            entity = new ShipmentJpaEntity(shipment);
        } else {
            entity.updateExisting(shipment);
            repository.flush();
            entity.addMissingCustodyTransfers(shipment.custodyTimeline());
        }
        return repository.save(entity).toDomain();
    }

    @Override
    public Optional<Shipment> findById(UUID tenantId, UUID shipmentId) {
        return repository.findByIdAndTenantId(shipmentId, tenantId).map(ShipmentJpaEntity::toDomain);
    }

    @Override
    public boolean exists(UUID tenantId, UUID shipmentId) {
        return repository.existsByIdAndTenantId(shipmentId, tenantId);
    }

    @Override
    public List<Shipment> findAll(UUID tenantId) {
        return repository.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(ShipmentJpaEntity::toDomain)
                .toList();
    }
}
