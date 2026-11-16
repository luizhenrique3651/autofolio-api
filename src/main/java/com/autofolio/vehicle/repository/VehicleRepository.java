package com.autofolio.vehicle.repository;

import com.autofolio.vehicle.domain.Vehicle;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * Repositório dos veículos. As consultas filtradas usam {@code Specification} (filtros
 * opcionais sem os problemas de parâmetro nulo do JPQL).
 */
@Repository
public interface VehicleRepository
        extends JpaRepository<Vehicle, UUID>, JpaSpecificationExecutor<Vehicle> {
}
