package com.autofolio.vehicle.dto;

import com.autofolio.cashflow.domain.CashFlowCategory;
import com.autofolio.cashflow.domain.CashFlowEntry;
import com.autofolio.shared.web.ResponseFormat;
import com.autofolio.vehicle.domain.FuelType;
import com.autofolio.vehicle.domain.TransmissionType;
import com.autofolio.vehicle.domain.Vehicle;
import com.autofolio.vehicle.domain.VehicleCondition;
import com.autofolio.vehicle.domain.VehiclePhoto;
import com.autofolio.vehicle.domain.VehicleStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Detalhe do veículo do vendedor: especificações, fotos em ordem, despesas vinculadas e o custo
 * total (soma das despesas). Sem o id do dono.
 */
public record VehicleDetailDto(
        UUID id,
        VehicleStatus status,
        String brand,
        String model,
        int yearFab,
        int yearMod,
        int km,
        String color,
        String engine,
        TransmissionType transmission,
        FuelType fuel,
        VehicleCondition condition,
        BigDecimal askingPrice,
        String description,
        List<Photo> photos,
        List<Expense> expenses,
        BigDecimal totalCost,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** Foto do veículo. */
    public record Photo(UUID id, String url, int position) {

        static Photo from(VehiclePhoto photo) {
            return new Photo(photo.getId(), photo.getUrl(), photo.getPosition());
        }
    }

    /** Despesa vinculada ao veículo. */
    public record Expense(UUID id, CashFlowCategory category, BigDecimal amount,
            LocalDate entryDate, String description) {

        static Expense from(CashFlowEntry entry) {
            return new Expense(entry.getId(), entry.getCategory(),
                    ResponseFormat.money(entry.getAmount()),
                    entry.getEntryDate(), entry.getDescription());
        }
    }

    /**
     * Monta o detalhe a partir da entidade, das fotos, das despesas e do custo total já somado.
     */
    public static VehicleDetailDto of(Vehicle vehicle, List<VehiclePhoto> photos,
            List<CashFlowEntry> expenses, BigDecimal totalCost) {
        return new VehicleDetailDto(vehicle.getId(), vehicle.getStatus(), vehicle.getBrand(),
                vehicle.getModel(), vehicle.getYearFab(), vehicle.getYearMod(), vehicle.getKm(),
                vehicle.getColor(), vehicle.getEngine(), vehicle.getTransmission(),
                vehicle.getFuel(), vehicle.getCondition(),
                ResponseFormat.money(vehicle.getAskingPrice()), vehicle.getDescription(),
                photos.stream().map(Photo::from).toList(),
                expenses.stream().map(Expense::from).toList(),
                ResponseFormat.money(totalCost),
                ResponseFormat.utc(vehicle.getCreatedAt()),
                ResponseFormat.utc(vehicle.getUpdatedAt()));
    }
}
