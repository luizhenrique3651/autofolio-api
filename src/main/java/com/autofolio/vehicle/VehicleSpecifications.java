package com.autofolio.vehicle;

import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleStatus;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Critérios da listagem de veículos. Todos começam pelo dono e por {@code deleted_at IS NULL}.
 */
final class VehicleSpecifications {

    private VehicleSpecifications() {
    }

    static Specification<Vehicle> of(UUID userId, VehicleStatus status, String brand,
            BigDecimal minPrice, BigDecimal maxPrice) {
        Specification<Vehicle> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("userId"), userId), cb.isNull(root.get("deletedAt")));
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (brand != null) {
            var normalized = brand.strip().toLowerCase(Locale.ROOT);
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("brand")), normalized));
        }
        if (minPrice != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("askingPrice"), minPrice));
        }
        if (maxPrice != null) {
            spec = spec.and((root, query, cb) ->
                    cb.lessThanOrEqualTo(root.get("askingPrice"), maxPrice));
        }
        return spec;
    }
}
