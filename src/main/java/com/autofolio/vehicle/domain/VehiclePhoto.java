package com.autofolio.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/**
 * Foto de um veículo, somente leitura por enquanto (o upload é da AF-020).
 */
@Entity
@Immutable
@Table(name = "vehicle_photos")
@Getter
@NoArgsConstructor
public class VehiclePhoto {

    @Id
    private UUID id;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(nullable = false)
    private int position;
}
