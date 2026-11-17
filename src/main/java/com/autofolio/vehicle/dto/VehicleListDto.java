package com.autofolio.vehicle.dto;

import com.autofolio.shared.web.ResponseFormat;
import com.autofolio.vehicle.domain.FuelType;
import com.autofolio.vehicle.domain.TransmissionType;
import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleCondition;
import com.autofolio.vehicle.domain.VehicleStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Item da listagem de veículos: dados do anúncio, sem descrição nem dados de custo.
 */
public record VehicleListDto(
        UUID id,
        VehicleStatus status,
        String brand,
        String model,
        int yearFab,
        int yearMod,
        int km,
        String color,
        TransmissionType transmission,
        FuelType fuel,
        VehicleCondition condition,
        BigDecimal askingPrice,
        OffsetDateTime createdAt) {

    /**
     * Converte a entidade no item da listagem.
     */
    public static VehicleListDto from(Vehicle vehicle) {
        return new VehicleListDto(vehicle.getId(), vehicle.getStatus(), vehicle.getBrand(),
                vehicle.getModel(), vehicle.getYearFab(), vehicle.getYearMod(), vehicle.getKm(),
                vehicle.getColor(), vehicle.getTransmission(), vehicle.getFuel(),
                vehicle.getCondition(), ResponseFormat.money(vehicle.getAskingPrice()),
                ResponseFormat.utc(vehicle.getCreatedAt()));
    }
}
