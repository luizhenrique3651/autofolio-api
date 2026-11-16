package com.autofolio.vehicle.repository;

import com.autofolio.vehicle.domain.VehiclePhoto;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositório das fotos de veículo.
 */
@Repository
public interface VehiclePhotoRepository extends JpaRepository<VehiclePhoto, UUID> {

    /**
     * Fotos do veículo na ordem de exibição.
     */
    List<VehiclePhoto> findByVehicleIdOrderByPositionAscIdAsc(UUID vehicleId);
}
