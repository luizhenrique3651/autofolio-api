package com.autofolio.vehicle.dto;

import com.autofolio.vehicle.domain.VehicleStatus;
import java.math.BigDecimal;

/**
 * Filtros, paginação e ordenação da listagem de veículos, como chegam na requisição (ainda não
 * validados).
 */
public record VehicleListFilter(
        VehicleStatus status,
        String brand,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        int page,
        int size,
        String sort) {
}
