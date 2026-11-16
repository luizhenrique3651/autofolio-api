package com.autofolio.vehicle.dto;

import com.autofolio.vehicle.domain.VehicleStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Corpo da troca de status. Só as transições DRAFT→FOR_SALE, FOR_SALE→RESERVED e
 * RESERVED→FOR_SALE são aceitas; SOLD só pelo endpoint de venda.
 */
public record UpdateVehicleStatusRequest(
        @NotNull(message = "Status é obrigatório.")
        @Schema(description = "Novo status: FOR_SALE ou RESERVED", example = "FOR_SALE")
        VehicleStatus status) {
}
